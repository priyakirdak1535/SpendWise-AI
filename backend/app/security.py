"""
Password hashing and session tokens.

Hashing: Argon2id via argon2-cffi when installed (production path, listed in requirements.txt).
         If argon2-cffi is missing we fall back to scrypt (stdlib, memory-hard, also an OWASP-
         recognised algorithm). The algorithm is encoded in the hash string, so hashes made by
         either path verify correctly.
         NOTE: the Argon2id path could NOT be executed in the build sandbox (package unavailable
         offline); only the scrypt path is covered by executed tests.
Tokens:  short-lived HS256 JWTs with a per-user `ver` claim; logout / delete bumps `ver` so
         previously issued tokens stop working immediately.
"""
import base64
import hashlib
import hmac
import os
import time
import uuid

import jwt

from .errors import AuthError

try:  # pragma: no cover - exercised only where argon2-cffi is installed
    from argon2 import PasswordHasher as _Argon2
    from argon2.exceptions import InvalidHashError, VerificationError, VerifyMismatchError
    _A2 = _Argon2()
except Exception:  # ImportError or broken install
    _A2 = None

SCRYPT_N, SCRYPT_R, SCRYPT_P = 2 ** 15, 8, 1
ISSUER = "spendwise-api"
ALGO = "HS256"


def argon2_available() -> bool:
    return _A2 is not None


def _scrypt(password: str, salt: bytes, n=SCRYPT_N, r=SCRYPT_R, p=SCRYPT_P) -> bytes:
    return hashlib.scrypt(password.encode(), salt=salt, n=n, r=r, p=p, maxmem=128 * 1024 * 1024, dklen=32)


def hash_password(password: str) -> str:
    if _A2 is not None:  # pragma: no cover
        return _A2.hash(password)
    salt = os.urandom(16)
    h = _scrypt(password, salt)
    return "scrypt$%d$%d$%d$%s$%s" % (SCRYPT_N, SCRYPT_R, SCRYPT_P,
                                      base64.b64encode(salt).decode(), base64.b64encode(h).decode())


def verify_password(password: str, stored: str) -> bool:
    try:
        if stored.startswith("$argon2"):
            if _A2 is None:  # pragma: no cover
                return False
            return _A2.verify(stored, password)  # pragma: no cover
        if stored.startswith("scrypt$"):
            _, n, r, p, salt, h = stored.split("$")
            calc = _scrypt(password, base64.b64decode(salt), int(n), int(r), int(p))
            return hmac.compare_digest(calc, base64.b64decode(h))
    except Exception:
        return False
    return False


_DUMMY = None


def dummy_verify(password: str) -> None:
    """Spend the same time as a real verification when the account does not exist (timing equalisation)."""
    global _DUMMY
    if _DUMMY is None:
        _DUMMY = hash_password("dummy-password-for-timing-equalisation")
    verify_password(password, _DUMMY)


def create_token(user_id: str, token_version: int, secret: str, ttl_minutes: int, now: float = None) -> str:
    now = int(now if now is not None else time.time())
    payload = {"sub": user_id, "ver": token_version, "iat": now, "exp": now + ttl_minutes * 60,
               "iss": ISSUER, "jti": uuid.uuid4().hex}
    return jwt.encode(payload, secret, algorithm=ALGO)


def decode_token(token: str, secret: str) -> dict:
    try:
        claims = jwt.decode(token, secret, algorithms=[ALGO], issuer=ISSUER,
                            options={"require": ["exp", "sub", "iat", "iss"]})
    except Exception:
        raise AuthError("Invalid or expired session.")
    if not isinstance(claims.get("sub"), str) or not isinstance(claims.get("ver"), int):
        raise AuthError("Invalid or expired session.")
    return claims
