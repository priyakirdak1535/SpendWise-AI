"""
FastAPI HTTP layer - deliberately thin: it only parses HTTP, calls Service, and maps errors.
STATUS: written carefully but NOT EXECUTED in the build sandbox (FastAPI could not be installed
offline). Run tests/test_http_api.py on your machine after `pip install -r requirements.txt`.

Run (Windows PowerShell):  uvicorn --factory backend.app.main:app_factory --host 127.0.0.1 --port 8000
Production: terminate TLS in front (reverse proxy / load balancer) and set SPENDWISE_ENV=production.
"""
import json
import logging
import uuid

from fastapi import Depends, FastAPI, Header, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import HTMLResponse, JSONResponse, Response

from .config import load_settings
from .errors import AppError, AuthError, PayloadTooLarge, RateLimited, ValidationFailed, public_error
from .ratelimit import SlidingWindowLimiter
from .service import Service

log = logging.getLogger("spendwise")


def create_app(settings=None, service=None) -> FastAPI:
    settings = settings or load_settings()
    svc = service or Service(settings)
    limiter = SlidingWindowLimiter(settings.rate_limit_per_minute, 60.0)
    app = FastAPI(title="SpendWise AI API", version="1.0.0",
                  docs_url="/docs" if settings.docs_enabled else None,
                  redoc_url=None, openapi_url="/openapi.json" if settings.docs_enabled else None)

    if settings.allowed_origins:     # empty tuple => no browser origin is allowed (native app does not need CORS)
        app.add_middleware(CORSMiddleware, allow_origins=list(settings.allowed_origins), allow_credentials=False,
                           allow_methods=["GET", "POST", "PUT", "DELETE"], allow_headers=["Authorization", "Content-Type"])

    @app.middleware("http")
    async def guard(request: Request, call_next):
        rid = uuid.uuid4().hex[:12]
        request.state.rid = rid
        try:
            client = request.client.host if request.client else "-"
            if not limiter.allow(f"{client}|{request.url.path}"):
                raise RateLimited()
            cl = request.headers.get("content-length")
            if cl and cl.isdigit() and int(cl) > settings.max_body_bytes:
                return JSONResponse({"error": {"code": "payload_too_large", "message": "Request too large.",
                                               "request_id": rid}}, status_code=413)
            resp = await call_next(request)
        except Exception as exc:  # noqa: BLE001
            status, body = public_error(exc, rid)
            if status == 500:
                log.error("unhandled %s [%s]", type(exc).__name__, rid)   # type only, never the message/traceback
            return JSONResponse(body, status_code=status)
        resp.headers["X-Content-Type-Options"] = "nosniff"
        resp.headers["Cache-Control"] = "no-store"
        resp.headers["X-Request-ID"] = rid
        return resp

    @app.exception_handler(AppError)
    async def app_error(request: Request, exc: AppError):
        status, body = public_error(exc, getattr(request.state, "rid", None))
        return JSONResponse(body, status_code=status)

    @app.exception_handler(Exception)
    async def any_error(request: Request, exc: Exception):
        rid = getattr(request.state, "rid", None)
        log.error("unhandled %s [%s]", type(exc).__name__, rid)
        status, body = public_error(exc, rid)
        return JSONResponse(body, status_code=status)

    async def read_json(request: Request):
        """Single choke point for request bodies: size limit (also for chunked uploads) + safe JSON parsing."""
        raw = await request.body()
        if len(raw) > settings.max_body_bytes:
            raise PayloadTooLarge()
        try:
            return json.loads(raw.decode("utf-8")) if raw else {}
        except (ValueError, UnicodeDecodeError):
            raise ValidationFailed("Request body must be valid JSON.")

    def current_user(authorization: str = Header(default="")):
        if not authorization.lower().startswith("bearer "):
            raise AuthError("Missing credentials.")
        return svc.authenticate(authorization[7:].strip())

    # NOTE: bodies are taken as raw dicts and validated by Service (strict allow-lists, extra keys rejected).
    @app.get("/health")
    def health():
        return {"status": "ok"}

    @app.get("/", response_class=HTMLResponse)
    def web_ui():
        import os
        frontend_path = os.path.join(os.path.dirname(__file__), "..", "..", "frontend", "index.html")
        if os.path.exists(frontend_path):
            with open(frontend_path, "r", encoding="utf-8") as f:
                return f.read()
        return "<h1>SpendWise AI API is running.</h1><p>Visit <a href='/docs'>/docs</a></p>"

    @app.post("/auth/register", status_code=201)
    async def register(request: Request):
        return svc.register(await read_json(request))

    @app.post("/auth/login")
    async def login(request: Request):
        return svc.login(await read_json(request), request.client.host if request.client else "-")

    @app.post("/auth/logout")
    def logout(ctx=Depends(current_user)):
        return svc.logout(ctx)

    @app.get("/consent")
    def get_consent(ctx=Depends(current_user)):
        return svc.get_consents(ctx)

    @app.put("/consent")
    async def put_consent(request: Request, ctx=Depends(current_user)):
        return svc.set_consents(ctx, await read_json(request))

    @app.get("/budget/profile")
    def get_profile(ctx=Depends(current_user)):
        return svc.get_profile(ctx)

    @app.put("/budget/profile")
    async def put_profile(request: Request, ctx=Depends(current_user)):
        return svc.put_profile(ctx, await read_json(request))

    @app.get("/summaries")
    def list_summaries(ctx=Depends(current_user)):
        return svc.list_summaries(ctx)

    @app.get("/summaries/{month}")
    def get_summary(month: str, ctx=Depends(current_user)):
        return svc.get_summary(ctx, month)

    @app.put("/summaries/{month}")
    async def put_summary(month: str, request: Request, ctx=Depends(current_user)):
        return svc.put_summary(ctx, month, await read_json(request))

    @app.post("/ai/insight")
    async def insight(request: Request, ctx=Depends(current_user)):
        return svc.insight(ctx, await read_json(request))

    @app.post("/ai/ask")
    async def ask(request: Request, ctx=Depends(current_user)):
        return svc.ask(ctx, await read_json(request))

    @app.post("/analytics/forecast")
    async def forecast(request: Request, ctx=Depends(current_user)):
        return svc.forecast(ctx, await read_json(request))

    @app.post("/analytics/unusual")
    async def unusual(request: Request, ctx=Depends(current_user)):
        return svc.check_unusual(ctx, await read_json(request))

    @app.get("/reports/{month}/pdf")
    def report_pdf(month: str, ctx=Depends(current_user)):
        return Response(svc.monthly_pdf(ctx, month), media_type="application/pdf",
                        headers={"Content-Disposition": f'attachment; filename="spendwise_{month[:7]}.pdf"'})

    @app.delete("/me")
    async def delete_me(request: Request, ctx=Depends(current_user)):
        return svc.delete_account(ctx, await read_json(request))

    return app


def app_factory():       # for: uvicorn --factory backend.app.main:app_factory
    return create_app()
