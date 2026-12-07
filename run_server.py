"""Dev launcher: loads .env (simple KEY=VALUE parser, no extra dependency) then starts uvicorn on localhost only."""
import os
import sys


def load_env(path=".env"):
    if not os.path.exists(path):
        sys.exit("Missing .env - copy .env.example to .env and set SPENDWISE_JWT_SECRET first.")
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.split("#", 1)[0].strip()
            if "=" in line:
                k, v = line.split("=", 1)
                os.environ.setdefault(k.strip(), v.strip())


if __name__ == "__main__":
    load_env()
    import uvicorn
    uvicorn.run("backend.app.main:app_factory", factory=True, host="127.0.0.1", port=8000)
