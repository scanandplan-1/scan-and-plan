import hashlib
import secrets

from fastapi import HTTPException
from pwdlib import PasswordHash

passwords = PasswordHash.recommended()


def fail(status, msg):
    raise HTTPException(status, msg)


def digest(s):
    return hashlib.sha256(s.encode()).hexdigest()


def tokens():
    a, r = secrets.token_urlsafe(32), secrets.token_urlsafe(32)
    return dict(access_token=a, refresh_token=r, token_type="Bearer", expires_in=900)
