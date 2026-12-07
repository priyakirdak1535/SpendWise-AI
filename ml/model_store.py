"""
Model persistence with integrity checking.

Pickle/joblib files can execute code when loaded, so:
  * models are only ever loaded from ml/models/ by a fixed lowercase name
    (never from user uploads or user-supplied paths);
  * a SHA-256 manifest written at training time must match before loading;
  * any failure raises ModelIntegrityError and callers fall back to rule/statistics paths.
This protects against accidental corruption and casual tampering. It does NOT stop an
attacker who can write both the model file and the manifest - protect the directory with
filesystem permissions in deployment.
"""
import hashlib
import json
import os
import re

MODELS_DIR = os.path.join(os.path.dirname(__file__), "models")
_NAME = re.compile(r"^[a-z][a-z0-9_]{0,40}$")


class ModelIntegrityError(Exception):
    pass


def _paths(name, models_dir):
    if not _NAME.match(name):
        raise ModelIntegrityError("invalid model name")
    return os.path.join(models_dir, name + ".joblib"), os.path.join(models_dir, "manifest.json")


def _sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def save_model(obj, name, models_dir=MODELS_DIR):
    import joblib, sklearn
    os.makedirs(models_dir, exist_ok=True)
    mpath, man = _paths(name, models_dir)
    joblib.dump(obj, mpath)
    manifest = {}
    if os.path.exists(man):
        with open(man) as f:
            manifest = json.load(f)
    manifest[name] = {"sha256": _sha(mpath), "sklearn": sklearn.__version__}
    with open(man, "w") as f:
        json.dump(manifest, f, indent=2)


def load_model(name, models_dir=MODELS_DIR):
    import joblib
    mpath, man = _paths(name, models_dir)
    try:
        with open(man) as f:
            expected = json.load(f)[name]["sha256"]
        if _sha(mpath) != expected:
            raise ModelIntegrityError("model checksum mismatch")
        return joblib.load(mpath)
    except ModelIntegrityError:
        raise
    except Exception as e:
        raise ModelIntegrityError("model unavailable") from e
