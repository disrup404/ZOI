import unittest
from unittest.mock import patch

from fastapi import HTTPException
from fastapi.testclient import TestClient

from app import main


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

    @patch("app.main.verify_firebase_claims", return_value={"admin": True, "sub": "admin-user"})
    async def test_admin_claim_allows_dashboard_access(self, _verify):
        uid = await main.require_admin_user("Bearer valid-token")
        self.assertEqual(uid, "admin-user")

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

    def test_admin_dashboard_static_page_is_served(self):
        with TestClient(main.app) as client:
            response = client.get("/admin/")
        self.assertEqual(response.status_code, 200)
        self.assertIn("Administrator sign in", response.text)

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
