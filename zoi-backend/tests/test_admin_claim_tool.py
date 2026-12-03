import unittest
from unittest.mock import patch, Mock

from scripts import set_admin_claim


class AdminClaimToolTests(unittest.TestCase):
    def test_grant_preserves_other_custom_claims(self):
        claims = set_admin_claim.build_custom_claims(
            {"billing_tier": "pro", "support": True},
            revoke=False,
        )
        self.assertEqual(claims, {"billing_tier": "pro", "support": True, "admin": True})

    def test_revoke_removes_only_admin_claim(self):
        claims = set_admin_claim.build_custom_claims(
            {"billing_tier": "pro", "admin": True},
            revoke=True,
        )
        self.assertEqual(claims, {"billing_tier": "pro"})

    def test_revoke_is_idempotent(self):
        self.assertEqual(set_admin_claim.build_custom_claims({}, revoke=True), {})

    @patch("scripts.set_admin_claim.auth.set_custom_user_claims")
    @patch("scripts.set_admin_claim.auth.get_user")
    def test_grant_refuses_unverified_email(self, get_user, set_claims):
        get_user.return_value = Mock(
            email_verified=False,
            custom_claims={"support": True},
        )
        with self.assertRaises(SystemExit) as raised:
            set_admin_claim.update_admin_claim("uid-123")
        self.assertIn("verify", str(raised.exception).lower())
        set_claims.assert_not_called()

    @patch("scripts.set_admin_claim.auth.set_custom_user_claims")
    @patch("scripts.set_admin_claim.auth.get_user")
    def test_grant_sets_admin_claim_for_verified_user(self, get_user, set_claims):
        get_user.return_value = Mock(
            email_verified=True,
            custom_claims={"support": True},
        )
        claims = set_admin_claim.update_admin_claim("uid-123")
        self.assertEqual(claims, {"support": True, "admin": True})
        set_claims.assert_called_once_with("uid-123", claims, app=None)


if __name__ == "__main__":
    unittest.main()
