import unittest
import os
import time
import json
from unittest.mock import AsyncMock, patch

from redis.exceptions import RedisError

from fastapi import HTTPException
from fastapi.testclient import TestClient

from app import main
from types import SimpleNamespace


class UserRateLimitTests(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        main._rate_limit_events.clear()

    async def test_chat_limit_returns_429_after_twenty_requests(self):
        for _ in range(20):
            await main.enforce_user_rate_limit("user-a", "chat")

        with self.assertRaises(HTTPException) as raised:
            await main.enforce_user_rate_limit("user-a", "chat")

        self.assertEqual(raised.exception.status_code, 429)
        self.assertIn("Retry-After", raised.exception.headers)

    async def test_limits_are_separate_per_user(self):
        for _ in range(20):
            await main.enforce_user_rate_limit("user-a", "chat")

        await main.enforce_user_rate_limit("user-b", "chat")

    async def test_redis_rate_limit_uses_shared_metrics_keys(self):
        redis_client = AsyncMock()
        redis_client.eval.return_value = [1, 0]
        with patch.object(main, "_redis_rate_limit_client", redis_client):
            await main.enforce_user_rate_limit("redis-user", "chat")
        redis_client.eval.assert_awaited_once()
        arguments = redis_client.eval.await_args.args
        self.assertEqual(arguments[1], 3)
        self.assertEqual(arguments[2], "jane:rate-limit:chat:redis-user")
        self.assertEqual(arguments[3], "jane:metrics:requests:chat")
        self.assertEqual(arguments[4], "jane:metrics:active-accounts")

    async def test_redis_rate_limit_returns_429_with_retry_after(self):
        redis_client = AsyncMock()
        redis_client.eval.return_value = [0, 12]
        with patch.object(main, "_redis_rate_limit_client", redis_client):
            with self.assertRaises(HTTPException) as raised:
                await main.enforce_user_rate_limit("redis-user", "chat")
        self.assertEqual(raised.exception.status_code, 429)
        self.assertEqual(raised.exception.headers["Retry-After"], "12")

    async def test_redis_failure_fails_closed(self):
        redis_client = AsyncMock()
        redis_client.eval.side_effect = RedisError("redis unavailable")
        with patch.object(main, "_redis_rate_limit_client", redis_client):
            with self.assertRaises(HTTPException) as raised:
                await main.enforce_user_rate_limit("redis-user", "chat")
        self.assertEqual(raised.exception.status_code, 503)


    async def test_chat_auth_requires_bearer_token(self):
        with self.assertRaises(HTTPException) as raised:
            await main.require_firebase_user(None)
        self.assertEqual(raised.exception.status_code, 401)

    @patch("app.main.verify_firebase_claims", return_value={"sub": "account-123"})
    async def test_chat_auth_returns_authenticated_uid(self, _verify):
        uid = await main.require_firebase_user("Bearer valid-token")
        self.assertEqual(uid, "account-123")

    @patch("app.main.verify_firebase_claims", side_effect=ValueError("bad token"))
    async def test_chat_auth_rejects_invalid_token(self, _verify):
        with self.assertRaises(HTTPException) as raised:
            await main.require_firebase_user("Bearer invalid-token")
        self.assertEqual(raised.exception.status_code, 401)

    @patch.dict("os.environ", {"FIREBASE_APP_CHECK_REQUIRED": "true"})
    @patch("app.main.verify_firebase_claims", return_value={"sub": "account-123"})
    async def test_app_check_required_rejects_missing_attestation(self, _verify):
        with self.assertRaises(HTTPException) as raised:
            await main.require_firebase_user("Bearer valid-token")
        self.assertEqual(raised.exception.status_code, 401)
        self.assertIn("attestation", raised.exception.detail.lower())

    @patch.dict("os.environ", {"FIREBASE_APP_CHECK_REQUIRED": "true", "FIREBASE_APP_ID": "jane-android-app"})
    @patch("app.main.verify_firebase_claims", return_value={"sub": "account-123"})
    async def test_app_check_required_rejects_invalid_attestation(self, _verify):
        with patch.object(main, "get_firebase_admin_app", return_value=object()):
            with patch.object(main.firebase_admin_app_check, "verify_token", side_effect=ValueError("invalid token")):
                with self.assertRaises(HTTPException) as raised:
                    await main.require_firebase_user("Bearer valid-token", "invalid-app-check")
        self.assertEqual(raised.exception.status_code, 401)
        self.assertIn("installation", raised.exception.detail.lower())

    @patch.dict("os.environ", {"FIREBASE_APP_CHECK_REQUIRED": "true", "FIREBASE_APP_ID": "jane-android-app"})
    @patch("app.main.verify_firebase_claims", return_value={"sub": "account-123"})
    async def test_app_check_required_accepts_valid_attestation(self, _verify):
        admin_app = object()
        with patch.object(main, "get_firebase_admin_app", return_value=admin_app):
            with patch.object(
                main.firebase_admin_app_check,
                "verify_token",
                return_value={"app_id": "jane-android-app"},
            ) as verify:
                uid = await main.require_firebase_user("Bearer valid-token", "valid-app-check")
        self.assertEqual(uid, "account-123")
        verify.assert_called_once_with("valid-app-check", app=admin_app)

    @patch.dict("os.environ", {"ADMIN_EMAILS": "admin@example.com"})
    @patch("app.main.verify_firebase_claims", return_value={"email": "admin@example.com", "email_verified": True, "sub": "admin-user"})
    async def test_verified_allowlisted_email_allows_dashboard_access(self, _verify):
        uid = await main.require_admin_user("Bearer valid-token")
        self.assertEqual(uid, "admin-user")

    @patch.dict("os.environ", {"ADMIN_EMAILS": "admin@example.com"})
    @patch("app.main.verify_firebase_claims", return_value={"email": "admin@example.com", "email_verified": True, "sub": "admin-user"})
    async def test_admin_dashboard_is_rate_limited(self, _verify):
        for _ in range(30):
            await main.require_admin_user("Bearer valid-token")
        with self.assertRaises(HTTPException) as raised:
            await main.require_admin_user("Bearer valid-token")
        self.assertEqual(raised.exception.status_code, 429)
        self.assertIn("Retry-After", raised.exception.headers)

    @patch("app.main.verify_firebase_claims", return_value={"admin": True, "email_verified": False, "sub": "admin-user"})
    async def test_unverified_admin_email_is_forbidden(self, _verify):
        with self.assertRaises(HTTPException) as raised:
            await main.require_admin_user("Bearer valid-token")
        self.assertEqual(raised.exception.status_code, 403)
        self.assertIn("verify", raised.exception.detail.lower())

    @patch("app.main.verify_firebase_claims", return_value={"sub": "ordinary-user"})
    async def test_missing_admin_claim_is_forbidden(self, _verify):
        with self.assertRaises(HTTPException) as raised:
            await main.require_admin_user("Bearer valid-token")
        self.assertEqual(raised.exception.status_code, 403)

    @patch("app.main.verify_firebase_claims", side_effect=ValueError("bad token"))
    async def test_invalid_admin_token_is_unauthorized(self, _verify):
        with self.assertRaises(HTTPException) as raised:
            await main.require_admin_user("Bearer invalid-token")
        self.assertEqual(raised.exception.status_code, 401)

    def test_cors_rejects_untrusted_browser_origins(self):
        with TestClient(main.app) as client:
            response = client.options(
                "/v1/chat",
                headers={
                    "Origin": "https://untrusted.example",
                    "Access-Control-Request-Method": "POST",
                    "Access-Control-Request-Headers": "authorization,content-type",
                },
            )
        self.assertNotIn("access-control-allow-origin", response.headers)

    def test_cors_allows_the_hosted_jane_origin(self):
        with TestClient(main.app) as client:
            response = client.options(
                "/v1/chat",
                headers={
                    "Origin": "https://zoi-core.onrender.com",
                    "Access-Control-Request-Method": "POST",
                    "Access-Control-Request-Headers": "authorization,content-type",
                },
            )
        self.assertEqual(
            response.headers.get("access-control-allow-origin"),
            "https://zoi-core.onrender.com",
        )

    def test_admin_dashboard_static_page_is_served(self):
        with TestClient(main.app) as client:
            response = client.get("/admin/")
        self.assertEqual(response.status_code, 200)
        self.assertIn("Administrator sign in", response.text)
        self.assertIn('/admin/styles.css', response.text)
        self.assertIn('/admin/app.js', response.text)
        self.assertNotIn("<style>", response.text)
        self.assertNotIn("<script>", response.text)
        self.assertEqual(response.headers.get("X-Frame-Options"), "DENY")
        self.assertEqual(response.headers.get("X-Content-Type-Options"), "nosniff")
        self.assertEqual(response.headers.get("Permissions-Policy"), "camera=(), microphone=(), geolocation=()")
        self.assertEqual(response.headers.get("X-Permitted-Cross-Domain-Policies"), "none")
        csp = response.headers.get("Content-Security-Policy", "")
        self.assertIn("default-src 'self'", csp)
        self.assertIn("script-src 'self'", csp)
        self.assertNotIn("identitytoolkit.googleapis.com", csp.split("script-src", 1)[1].split(";", 1)[0])
        self.assertNotIn("unsafe-inline", csp)
        self.assertIn("style-src-attr 'none'", csp)
        self.assertIn("frame-ancestors 'none'", csp)
        self.assertIn("https://identitytoolkit.googleapis.com", csp)
        self.assertEqual(response.headers.get("Cache-Control"), "no-store")

    def test_admin_dashboard_assets_are_served(self):
        with TestClient(main.app) as client:
            css = client.get("/admin/styles.css")
            js = client.get("/admin/app.js")
        self.assertEqual(css.status_code, 200)
        self.assertIn("text/css", css.headers.get("Content-Type", ""))
        self.assertIn(".users-actions", css.text)
        self.assertEqual(js.status_code, 200)
        self.assertIn("javascript", js.headers.get("Content-Type", ""))
        self.assertIn("identitytoolkit.googleapis.com", js.text)


    async def test_admin_requests_do_not_count_as_active_chat_accounts(self):
        main._rate_limit_events.clear()
        main._rate_limit_events["admin-user"] = {"admin": [time.monotonic()]}
        overview = await main.admin_overview("admin-user")
        self.assertEqual(overview["admin_requests_last_minute"], 1)
        self.assertEqual(overview["active_accounts_last_minute"], 0)

    async def test_admin_overview_reads_shared_redis_metrics(self):
        redis_client = AsyncMock()
        redis_client.eval.return_value = [3, 4, 5, 6]
        with patch.object(main, "_redis_rate_limit_client", redis_client):
            with patch.object(main.app.state, "rate_limit_backend", "redis", create=True):
                overview = await main.admin_overview("admin-user")
        self.assertEqual(overview["rate_limit_backend"], "redis")
        self.assertEqual(overview["chat_requests_last_minute"], 3)
        self.assertEqual(overview["tts_requests_last_minute"], 4)
        self.assertEqual(overview["admin_requests_last_minute"], 5)
        self.assertEqual(overview["active_accounts_last_minute"], 6)
        self.assertEqual(redis_client.eval.await_args.args[1], 4)


    async def test_chat_and_tts_use_separate_buckets(self):
        for _ in range(20):
            await main.enforce_user_rate_limit("user-a", "chat")

        for _ in range(60):
            await main.enforce_user_rate_limit("user-a", "tts")

        with self.assertRaises(HTTPException) as raised:
            await main.enforce_user_rate_limit("user-a", "tts")

        self.assertEqual(raised.exception.status_code, 429)


if __name__ == "__main__":
    unittest.main()

class DeviceActionSchemaValidationTests(unittest.TestCase):
    def test_sms_accepts_international_phone_number(self):
        payload = main.ComposeSmsArgs(phone_number="+234 803-123-4567", message="Hello")
        self.assertEqual(payload.phone_number, "+234 803-123-4567")

    def test_sms_rejects_non_phone_characters(self):
        with self.assertRaises(ValueError):
            main.ComposeSmsArgs(phone_number="call-me-now", message="Hello")

    def test_sms_rejects_too_few_digits(self):
        with self.assertRaises(ValueError):
            main.ComposeSmsArgs(phone_number="++-", message="Hello")

    def test_email_accepts_valid_address(self):
        payload = main.ComposeEmailArgs(email="person@example.com", body="Hello")
        self.assertEqual(payload.email, "person@example.com")

    def test_email_rejects_malformed_address(self):
        with self.assertRaises(ValueError):
            main.ComposeEmailArgs(email="not-an-email", body="Hello")

    def test_device_action_schemas_reject_unexpected_arguments(self):
        with self.assertRaises(ValueError):
            main.SetAlarmArgs(hour=7, minute=30, phone_number="123")

    def test_timer_rejects_unexpected_arguments(self):
        with self.assertRaises(ValueError):
            main.SetTimerArgs(seconds=30, app_name="Clock")


class CalendarActionValidationTests(unittest.TestCase):
    def test_calendar_event_accepts_valid_local_times(self):
        payload = main.CreateCalendarEventArgs(
            title="Meeting",
            start_at="2026-12-04T10:00:00",
            end_at="2026-12-04T11:00:00",
        )
        self.assertEqual(payload.title, "Meeting")

    def test_calendar_event_rejects_end_without_start(self):
        with self.assertRaises(ValueError):
            main.CreateCalendarEventArgs(
                title="Meeting",
                end_at="2026-12-04T11:00:00",
            )

    def test_calendar_event_requires_start_date_and_time(self):
        with self.assertRaises(ValueError):
            main.CreateCalendarEventArgs(title="Meeting")

    def test_calendar_event_rejects_date_without_start_time(self):
        with self.assertRaises(ValueError):
            main.CreateCalendarEventArgs(
                title="Meeting",
                start_at="2026-12-04",
            )

    def test_calendar_event_defaults_to_optional_end_time(self):
        payload = main.CreateCalendarEventArgs(
            title="Meeting",
            start_at="2026-12-04T10:00:00",
        )
        self.assertIsNone(payload.end_at)

    def test_calendar_event_rejects_end_before_start(self):
        with self.assertRaises(ValueError):
            main.CreateCalendarEventArgs(
                title="Meeting",
                start_at="2026-12-04T11:00:00",
                end_at="2026-12-04T10:00:00",
            )

    def test_calendar_event_rejects_timezone_offsets_for_local_device_time(self):
        with self.assertRaises(ValueError):
            main.CreateCalendarEventArgs(
                title="Meeting",
                start_at="2026-12-04T10:00:00+01:00",
            )


class ProtectedRouteTests(unittest.TestCase):
    def test_chat_route_rejects_missing_authentication(self):
        with TestClient(main.app) as client:
            response = client.post("/v1/chat", json={"message": "Hello"})
        self.assertEqual(response.status_code, 401)
        self.assertEqual(response.headers.get("Cache-Control"), "no-store")

    def test_streaming_tts_route_rejects_missing_authentication(self):
        with TestClient(main.app) as client:
            response = client.post("/v1/tts/stream", json={"text": "Hello"})
        self.assertEqual(response.status_code, 401)

    def test_streaming_tts_no_longer_accepts_text_in_url(self):
        with TestClient(main.app) as client:
            response = client.get("/v1/tts/stream", params={"text": "private speech"})
        self.assertEqual(response.status_code, 405)

    def test_tts_route_rejects_missing_authentication(self):
        with TestClient(main.app) as client:
            response = client.post("/v1/tts", json={"text": "Hello"})
        self.assertEqual(response.status_code, 401)

    @patch.dict("os.environ", {"ADMIN_EMAILS": "admin@example.com"})
    @patch("app.main.verify_firebase_claims", return_value={"email": "admin@example.com", "email_verified": True, "sub": "admin-user"})
    def test_admin_cannot_disable_own_account(self, _verify):
        with TestClient(main.app) as client:
            response = client.post(
                "/v1/admin/users/admin-user/disabled",
                params={"disabled": "true"},
                headers={"Authorization": "Bearer valid-token"},
            )
        self.assertEqual(response.status_code, 400)
        self.assertIn("cannot disable your own", response.json()["detail"].lower())

    @patch("app.main.verify_firebase_claims", return_value={"sub": "ordinary-user"})
    def test_non_admin_cannot_access_admin_overview(self, _verify):
        with TestClient(main.app) as client:
            response = client.get(
                "/v1/admin/overview",
                headers={"Authorization": "Bearer valid-token"},
            )
        self.assertEqual(response.status_code, 403)


class SharedRateLimitTests(unittest.IsolatedAsyncioTestCase):
    async def test_redis_backend_allows_request_and_uses_uid_scoped_key(self):
        class FakeRedis:
            def __init__(self):
                self.args = None

            async def eval(self, *args):
                self.args = args
                return [1, 0]

        fake = FakeRedis()
        with patch.object(main, "_redis_rate_limit_client", fake):
            await main.enforce_user_rate_limit("user-redis", "chat")
        self.assertEqual(fake.args[1], 3)
        self.assertEqual(fake.args[2], "jane:rate-limit:chat:user-redis")
        self.assertEqual(fake.args[3], "jane:metrics:requests:chat")
        self.assertEqual(fake.args[4], "jane:metrics:active-accounts")
        self.assertEqual(fake.args[5], 20)
        self.assertEqual(fake.args[6], 60000)
        self.assertEqual(fake.args[8], "chat")
        self.assertEqual(fake.args[9], "user-redis")

    async def test_redis_backend_returns_retry_after_when_limited(self):
        class FakeRedis:
            async def eval(self, *args):
                return [0, 17]

        with patch.object(main, "_redis_rate_limit_client", FakeRedis()):
            with self.assertRaises(HTTPException) as raised:
                await main.enforce_user_rate_limit("user-redis", "tts")
        self.assertEqual(raised.exception.status_code, 429)
        self.assertEqual(raised.exception.headers["Retry-After"], "17")

    async def test_redis_failure_fails_closed(self):
        class BrokenRedis:
            async def eval(self, *args):
                raise RuntimeError("redis unavailable")

        with patch.object(main, "_redis_rate_limit_client", BrokenRedis()):
            with self.assertRaises(HTTPException) as raised:
                await main.enforce_user_rate_limit("user-redis", "chat")
        self.assertEqual(raised.exception.status_code, 503)

    async def test_configured_redis_unavailability_fails_startup_closed(self):
        class BrokenRedis:
            closed = False

            async def ping(self):
                raise RuntimeError("redis unavailable")

            async def aclose(self):
                self.closed = True

        class FakeHttpClient:
            closed = False

            async def aclose(self):
                self.closed = True

        broken_redis = BrokenRedis()
        fake_http = FakeHttpClient()
        with patch.dict("os.environ", {"REDIS_URL": "redis://private-test"}):
            with patch("app.main.redis.from_url", return_value=broken_redis):
                with patch("app.main.httpx.AsyncClient", return_value=fake_http):
                    with self.assertRaises(RuntimeError):
                        async with main.lifespan(main.app):
                            self.fail("Startup must not continue without its configured shared limiter.")
        self.assertTrue(broken_redis.closed)
        self.assertTrue(fake_http.closed)


    async def test_redis_overview_returns_shared_recent_metrics(self):
        class FakeRedis:
            async def eval(self, *args):
                self.args = args
                return [2, 3, 1, 4]

        fake = FakeRedis()
        with patch.object(main, "_redis_rate_limit_client", fake):
            with patch.object(main, "require_admin_user", return_value="admin-user"):
                overview = await main.admin_overview("admin-user")
        self.assertEqual(overview["chat_requests_last_minute"], 2)
        self.assertEqual(overview["tts_requests_last_minute"], 3)
        self.assertEqual(overview["admin_requests_last_minute"], 1)
        self.assertEqual(overview["active_accounts_last_minute"], 4)
        self.assertEqual(fake.args[1], 4)



class FirebaseAppCheckTests(unittest.IsolatedAsyncioTestCase):
    @patch("app.main.verify_firebase_claims", return_value={"sub": "app-user"})
    async def test_app_check_is_optional_until_enforcement_is_enabled(self, _verify):
        with patch.dict("os.environ", {"FIREBASE_APP_CHECK_REQUIRED": "false"}):
            uid = await main.require_firebase_user("Bearer valid-token")
        self.assertEqual(uid, "app-user")

    @patch("app.main.verify_firebase_claims", return_value={"sub": "app-user"})
    async def test_required_app_check_rejects_missing_header(self, _verify):
        with patch.dict("os.environ", {"FIREBASE_APP_CHECK_REQUIRED": "true"}):
            with self.assertRaises(HTTPException) as raised:
                await main.require_firebase_user("Bearer valid-token")
        self.assertEqual(raised.exception.status_code, 401)

    @patch("app.main.verify_firebase_claims", return_value={"sub": "app-user"})
    @patch("app.main.firebase_admin_app_check.verify_token", side_effect=ValueError("invalid app check token"))
    @patch("app.main.get_firebase_admin_app", return_value=object())
    async def test_required_app_check_rejects_invalid_token(self, _admin, _verify_app, _verify_user):
        with patch.dict("os.environ", {"FIREBASE_APP_CHECK_REQUIRED": "true", "FIREBASE_APP_ID": "jane-android-app"}):
            with self.assertRaises(HTTPException) as raised:
                await main.require_firebase_user("Bearer valid-token", "invalid-app-token")
        self.assertEqual(raised.exception.status_code, 401)

    @patch("app.main.verify_firebase_claims", return_value={"sub": "app-user"})
    @patch("app.main.firebase_admin_app_check.verify_token", return_value={"app_id": "jane-android-app"})
    @patch("app.main.get_firebase_admin_app", return_value=object())
    async def test_required_app_check_accepts_only_the_configured_android_app(self, _admin, verify_app, _verify_user):
        with patch.dict("os.environ", {"FIREBASE_APP_CHECK_REQUIRED": "true", "FIREBASE_APP_ID": "jane-android-app"}):
            uid = await main.require_firebase_user("Bearer valid-token", "valid-app-token")
        self.assertEqual(uid, "app-user")
        verify_app.assert_called_once()
    @patch("app.main.verify_firebase_claims", return_value={"sub": "app-user"})
    @patch("app.main.firebase_admin_app_check.verify_token", return_value={"app_id": "another-firebase-app"})
    @patch("app.main.get_firebase_admin_app", return_value=object())
    async def test_required_app_check_rejects_a_different_registered_app(self, _admin, _verify_app, _verify_user):
        with patch.dict("os.environ", {"FIREBASE_APP_CHECK_REQUIRED": "true", "FIREBASE_APP_ID": "jane-android-app"}):
            with self.assertRaises(HTTPException) as raised:
                await main.require_firebase_user("Bearer valid-token", "valid-app-token")
        self.assertEqual(raised.exception.status_code, 401)

    @patch("app.main.verify_firebase_claims", return_value={"sub": "app-user"})
    async def test_required_app_check_fails_closed_without_expected_app_id(self, _verify_user):
        with patch.dict("os.environ", {"FIREBASE_APP_CHECK_REQUIRED": "true", "FIREBASE_APP_ID": ""}):
            with self.assertRaises(HTTPException) as raised:
                await main.require_firebase_user("Bearer valid-token", "valid-app-token")
        self.assertEqual(raised.exception.status_code, 503)

    @patch("app.main.get_firebase_admin_app", return_value=object())
    @patch("app.main.verify_firebase_claims", return_value={"sub": "app-user"})
    def test_chat_route_rejects_missing_app_check_when_enforced(self, _verify_user, _admin_app):
        with patch.dict("os.environ", {
            "FIREBASE_APP_CHECK_REQUIRED": "true",
            "FIREBASE_APP_ID": "jane-android-app",
            "FIREBASE_SERVICE_ACCOUNT_JSON": "{}",
        }):
            with TestClient(main.app) as client:
                response = client.post(
                    "/v1/chat",
                    headers={"Authorization": "Bearer valid-token"},
                    json={"message": "Hello"},
                )
        self.assertEqual(response.status_code, 401)
        self.assertIn("attestation", response.json()["detail"].lower())



class ChatStreamingTests(unittest.IsolatedAsyncioTestCase):
    class FakeProviderResponse:
        def __init__(self, lines, is_error=False, status_code=200):
            self.lines = lines
            self.is_error = is_error
            self.status_code = status_code

        async def __aenter__(self):
            return self

        async def __aexit__(self, exc_type, exc, traceback):
            return False

        async def aiter_lines(self):
            for line in self.lines:
                yield line

    class FakeHttpClient:
        def __init__(self, lines, is_error=False, status_code=200):
            self.response = ChatStreamingTests.FakeProviderResponse(
                lines,
                is_error=is_error,
                status_code=status_code,
            )
            self.calls = []

        def stream(self, method, url, **kwargs):
            self.calls.append((method, url, kwargs))
            return self.response

    async def collect_sse(self, response):
        chunks = []
        async for chunk in response.body_iterator:
            chunks.append(chunk.decode("utf-8") if isinstance(chunk, bytes) else str(chunk))
        return "".join(chunks)

    def parse_sse(self, raw):
        events = []
        current_event = None
        for line in raw.splitlines():
            if line.startswith("event:"):
                current_event = line[6:].strip()
            elif line.startswith("data:") and current_event:
                events.append((current_event, json.loads(line[5:].strip())))
                current_event = None
        return events

    async def test_streaming_chat_emits_incremental_text_and_final_response(self):
        fake_http = self.FakeHttpClient([
            'data: {"model":"test-model","choices":[{"delta":{"content":"Hello "}}]}',
            'data: {"choices":[{"delta":{"content":"there."}}]}',
            "data: [DONE]",
        ])
        request = SimpleNamespace(
            app=SimpleNamespace(
                state=SimpleNamespace(http_client=fake_http)
            )
        )
        payload = main.ChatRequest(message="Hello", stream=True)
        with patch.dict("os.environ", {"OPENROUTER_API_KEY": "test-key"}):
            response = await main.chat(payload, request, "user-stream")
        events = self.parse_sse(await self.collect_sse(response))
        deltas = [data["text"] for event, data in events if event == "delta"]
        final = [data for event, data in events if event == "final"]
        self.assertEqual(deltas, ["Hello ", "there."])
        self.assertEqual(final[0]["reply"], "Hello there.")
        self.assertEqual(final[0]["model"], "test-model")
        self.assertEqual(fake_http.calls[0][0], "POST")
        self.assertTrue(fake_http.calls[0][2]["json"]["stream"])

    async def test_streaming_chat_preserves_and_validates_device_tool_calls(self):
        fake_http = self.FakeHttpClient([
            'data: {"model":"test-model","choices":[{"delta":{"content":"Opening the alarm screen. "}}]}',
            'data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call-1","type":"function","function":{"name":"set_alarm","arguments":"{\\"hour\\":7,"}}]}}]}',
            'data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\\"minute\\":30}"}}]}}]}',
            "data: [DONE]",
        ])
        request = SimpleNamespace(
            app=SimpleNamespace(
                state=SimpleNamespace(http_client=fake_http)
            )
        )
        payload = main.ChatRequest(message="Set an alarm for 7:30", stream=True)
        with patch.dict("os.environ", {"OPENROUTER_API_KEY": "test-key"}):
            response = await main.chat(payload, request, "user-stream")
        events = self.parse_sse(await self.collect_sse(response))
        final = [data for event, data in events if event == "final"][0]
        self.assertEqual(final["actions"][0]["name"], "set_alarm")
        self.assertEqual(final["actions"][0]["arguments"]["hour"], 7)
        self.assertEqual(final["actions"][0]["arguments"]["minute"], 30)
        self.assertEqual(final["action"], final["actions"][0])

    async def test_streaming_chat_reports_provider_errors_as_sse_events(self):
        fake_http = self.FakeHttpClient([], is_error=True, status_code=502)
        request = SimpleNamespace(
            app=SimpleNamespace(
                state=SimpleNamespace(http_client=fake_http)
            )
        )
        payload = main.ChatRequest(message="Hello", stream=True)
        with patch.dict("os.environ", {"OPENROUTER_API_KEY": "test-key"}):
            response = await main.chat(payload, request, "user-stream")
        events = self.parse_sse(await self.collect_sse(response))
        self.assertEqual(events[0][0], "error")
        self.assertIn("couldn't complete", events[0][1]["detail"])
        self.assertTrue(events[0][1]["retryable"])



class OpenRouterFallbackConfigurationTests(unittest.TestCase):
    def test_mode_specific_fallbacks_take_precedence(self):
        with patch.dict("os.environ", {
            "OPENROUTER_CODE_FALLBACK_MODELS": "provider/backup-a, provider/backup-b",
            "OPENROUTER_FALLBACK_MODELS": "provider/global-backup",
        }):
            self.assertEqual(
                main._fallback_models_for("code", "provider/primary"),
                ["provider/backup-a", "provider/backup-b"],
            )

    def test_global_fallback_is_used_when_mode_specific_is_empty(self):
        with patch.dict("os.environ", {
            "OPENROUTER_CHAT_FALLBACK_MODELS": "",
            "OPENROUTER_FALLBACK_MODELS": "provider/backup",
        }):
            self.assertEqual(
                main._fallback_models_for("chat", "provider/primary"),
                ["provider/backup"],
            )

    def test_fallbacks_remove_primary_duplicates_and_limit_to_three(self):
        with patch.dict("os.environ", {
            "OPENROUTER_CHAT_FALLBACK_MODELS": "provider/primary,provider/a,provider/a,provider/b,provider/c,provider/d",
        }):
            self.assertEqual(
                main._fallback_models_for("chat", "provider/primary"),
                ["provider/a", "provider/b", "provider/c"],
            )

    def test_model_fallbacks_are_added_to_openrouter_request_in_priority_order(self):
        body = {"model": "provider/primary"}
        with patch.dict("os.environ", {"OPENROUTER_CHAT_FALLBACK_MODELS": "provider/backup"}):
            configured = main._apply_model_fallbacks(body, "chat", "provider/primary")
        self.assertEqual(configured, ["provider/backup"])
        self.assertEqual(body["models"], ["provider/primary", "provider/backup"])
        self.assertNotIn("model", body)

    def test_request_keeps_single_model_when_no_fallbacks_are_configured(self):
        with patch.dict(os.environ, {}, clear=True):
            body = {"model": "provider/primary"}
            configured = main._apply_model_fallbacks(body, "chat", "provider/primary")
        self.assertEqual(configured, [])
        self.assertEqual(body, {"model": "provider/primary"})

    def test_provider_error_metadata_excludes_provider_message_and_request_content(self):
        class FakeResponse:
            status_code = 429
            headers = {"x-request-id": "request-123"}

            def json(self):
                return {
                    "error": {
                        "type": "rate_limit",
                        "code": 429,
                        "message": "private prompt text must not be logged",
                        "metadata": {"provider_name": "Example Provider", "provider_code": "LIMITED"},
                    }
                }

        result = main._provider_error_metadata(FakeResponse())
        self.assertEqual(result["error_type"], "rate_limit")
        self.assertEqual(result["error_code"], "429")
        self.assertEqual(result["provider_name"], "Example Provider")
        self.assertEqual(result["request_id"], "request-123")
        self.assertNotIn("message", result)
