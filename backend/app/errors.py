"""Typed application errors and a single place that turns ANY exception into a safe public response."""
import uuid


class AppError(Exception):
    status = 400
    code = "bad_request"
    public_message = "The request could not be processed."

    def __init__(self, public_message=None, field=None):
        super().__init__(public_message or self.public_message)
        if public_message:
            self.public_message = public_message
        self.field = field


class ValidationFailed(AppError):
    status, code, public_message = 422, "validation_error", "Some input was invalid."


class AuthError(AppError):
    status, code, public_message = 401, "unauthorized", "Authentication failed."


class Forbidden(AppError):
    status, code, public_message = 403, "forbidden", "You do not have access to this resource."


class NotFound(AppError):
    status, code, public_message = 404, "not_found", "Not found."


class Conflict(AppError):
    status, code, public_message = 409, "conflict", "The request conflicts with existing data."


class ConsentRequired(AppError):
    status, code, public_message = 403, "consent_required", "This feature needs your consent first."


class PayloadTooLarge(AppError):
    status, code, public_message = 413, "payload_too_large", "Request too large."


class RateLimited(AppError):
    status, code, public_message = 429, "rate_limited", "Too many requests. Please try again later."


def public_error(exc: BaseException, request_id: str = None):
    """Return (http_status, json_body). Unknown exceptions never leak their message, paths or SQL."""
    rid = request_id or uuid.uuid4().hex[:12]
    if isinstance(exc, AppError):
        body = {"code": exc.code, "message": exc.public_message, "request_id": rid}
        if exc.field:
            body["field"] = exc.field
        return exc.status, {"error": body}
    return 500, {"error": {"code": "internal_error", "message": "Something went wrong.", "request_id": rid}}
