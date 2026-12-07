# Windows setup

Requirements: Windows 10/11, Python 3.11 or 3.12 from python.org (tick "Add to PATH"), PowerShell.

1. Open PowerShell in the project folder.
2. `py -3.12 -m venv .venv` then `.\.venv\Scripts\Activate.ps1`
   (if scripts are blocked: `Set-ExecutionPolicy -Scope Process RemoteSigned`).
3. `pip install -r requirements.txt`
4. Run tests: `python -m unittest discover -s tests -t .`  - expect 0 failures; the 8 HTTP tests now run instead of skipping.
   **If any HTTP test fails, that is the first time `main.py` has run - please report it.**
5. Train models on YOUR machine (model files are scikit-learn-version specific): `python -m ml.train`
6. `copy .env.example .env`, then generate a secret: `python -c "import secrets; print(secrets.token_urlsafe(48))"`
   and paste it after `SPENDWISE_JWT_SECRET=`.
7. `python run_server.py` -> API on `http://127.0.0.1:8000`, interactive docs at `/docs` (development mode only).

Bedrock (optional): configure AWS credentials via `aws configure` or an IAM role, set `SPENDWISE_BEDROCK_MODEL_ID`
and `AWS_REGION`, and wire `BedrockProvider` into `create_app` (not wired by default - the deterministic insights
work without it). This path has not been executed.

Production: run behind an HTTPS reverse proxy, set `SPENDWISE_ENV=production`, set explicit `SPENDWISE_ALLOWED_ORIGINS`
(or leave empty), and move the rate limiter to a shared store if you run more than one worker.

Android Studio: arrives with Part 2.
