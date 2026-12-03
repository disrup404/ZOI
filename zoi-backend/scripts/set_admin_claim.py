#!/usr/bin/env python3
"""Grant or revoke the Jane administrator custom claim for one Firebase UID."""

import argparse
import json
import os
from pathlib import Path

import firebase_admin
from firebase_admin import auth, credentials


def load_credentials():
    raw = os.getenv("FIREBASE_SERVICE_ACCOUNT_JSON", "").strip()
    if raw:
        return credentials.Certificate(json.loads(raw))
    credential_path = os.getenv("GOOGLE_APPLICATION_CREDENTIALS", "").strip()
    if credential_path:
        return credentials.Certificate(credential_path)
    raise SystemExit(
        "Set FIREBASE_SERVICE_ACCOUNT_JSON or GOOGLE_APPLICATION_CREDENTIALS "
        "to a private Firebase service-account credential."
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("uid", help="Firebase Authentication UID to update")
    parser.add_argument("--revoke", action="store_true", help="Remove the admin claim instead of granting it")
    args = parser.parse_args()

    app = firebase_admin.initialize_app(load_credentials(), name="jane-admin-claim-tool")
    user = auth.get_user(args.uid, app=app)
    claims = dict(user.custom_claims or {})
    if args.revoke:
        claims.pop("admin", None)
    else:
        claims["admin"] = True
    auth.set_custom_user_claims(args.uid, claims, app=app)
    action = "revoked from" if args.revoke else "granted to"
    print(f"Administrator access {action} UID {args.uid}.")
    print("The user must sign out and sign in again to receive a refreshed ID token.")


if __name__ == "__main__":
    main()
