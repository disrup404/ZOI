import unittest

from fastapi import HTTPException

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
