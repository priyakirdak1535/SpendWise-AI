"""Configuration from environment variables only. No secrets in code."""
import os
from dataclasses import dataclass, field
from typing import Tuple

_PLACEHOLDERS = ("change-me", "changeme", "replace", "example", "secret", "your-")


@dataclass(frozen=True)
class Settings:
    env: str = "development"
    jwt_secret: str = ""
    jwt_ttl_minutes: int = 30
    db_path: str = "spendwise_server.db"
    migrations_dir: str = os.path.join(os.path.dirname(__file__), "..", "..", "database", "migrations")
    allowed_origins: Tuple[str, ...] = ()
    max_body_bytes: int = 64 * 1024
    rate_limit_per_minute: int = 60
    bedrock_model_id: str = ""
    aws_region: str = ""
    backup_retention_days: int = 0          # 0 = no server backups; set honestly if you enable backups

    @property
    def is_production(self) -> bool:
        return self.env == "production"

    @property
    def docs_enabled(self) -> bool:
        return not self.is_production


def load_settings(env=None) -> Settings:
    e = os.environ if env is None else env
    s = Settings(
        env=e.get("SPENDWISE_ENV", "development").lower(),
        jwt_secret=e.get("SPENDWISE_JWT_SECRET", ""),
        jwt_ttl_minutes=int(e.get("SPENDWISE_JWT_TTL_MINUTES", "30")),
        db_path=e.get("SPENDWISE_DB_PATH", "spendwise_server.db"),
        allowed_origins=tuple(o.strip() for o in e.get("SPENDWISE_ALLOWED_ORIGINS", "").split(",") if o.strip()),
        max_body_bytes=int(e.get("SPENDWISE_MAX_BODY_BYTES", str(64 * 1024))),
        rate_limit_per_minute=int(e.get("SPENDWISE_RATE_LIMIT_PER_MINUTE", "60")),
        bedrock_model_id=e.get("SPENDWISE_BEDROCK_MODEL_ID", ""),
        aws_region=e.get("AWS_REGION", ""),
        backup_retention_days=int(e.get("SPENDWISE_BACKUP_RETENTION_DAYS", "0")),
    )
    validate_settings(s)
    return s


def validate_settings(s: Settings) -> None:
    if len(s.jwt_secret) < 32 or any(p in s.jwt_secret.lower() for p in _PLACEHOLDERS):
        raise RuntimeError("SPENDWISE_JWT_SECRET must be set to a random value of at least 32 characters "
                           "(see .env.example).")
    if s.is_production and ("*" in s.allowed_origins or not s.max_body_bytes):
        raise RuntimeError("Production requires explicit CORS origins and a request-size limit.")
    if not (1 <= s.jwt_ttl_minutes <= 1440):
        raise RuntimeError("JWT TTL must be between 1 and 1440 minutes.")
