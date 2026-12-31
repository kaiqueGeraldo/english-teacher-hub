"""Backup diário do Teacher Hub. Nunca registrar stderr, URLs ou conteúdo do banco."""
import hashlib
import http.client
import os
import re
import subprocess
import sys
import tempfile
import time
import uuid
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import unquote, urlsplit

import boto3
from botocore.config import Config
from botocore.exceptions import ClientError


def required(name):
    value = os.environ.get(name, "")
    if not value.strip() or any(c in value for c in "\r\n\0"):
        raise ValueError(name)
    return value


def database_env():
    db = urlsplit(required("DATABASE_URL"))
    if (db.scheme not in ("postgres", "postgresql") or not db.hostname
            or not db.hostname.endswith(".railway.internal") or not db.username
            or not db.password or not db.path.strip("/")):
        raise ValueError("DATABASE_URL")
    return dict(PGHOST=db.hostname, PGPORT=str(db.port or 5432),
                PGDATABASE=unquote(db.path[1:]), PGUSER=unquote(db.username),
                PGPASSWORD=unquote(db.password), PGCONNECT_TIMEOUT="15",
                PGSSLMODE="require", PGAPPNAME="teacher-hub-backup")


def storage():
    endpoint = required("R2_ENDPOINT")
    if not re.fullmatch(r"https://[0-9a-fA-F]{32}(?:\.(?:eu|fedramp))?\.r2\.cloudflarestorage\.com/?", endpoint):
        raise ValueError("R2_ENDPOINT")
    return boto3.client(
        "s3", endpoint_url=endpoint, region_name="auto",
        aws_access_key_id=required("R2_ACCESS_KEY_ID"),
        aws_secret_access_key=required("R2_SECRET_ACCESS_KEY"),
        config=Config(signature_version="s3v4", s3={"addressing_style": "path"},
                      connect_timeout=10, read_timeout=60, retries={"max_attempts": 3},
                      request_checksum_calculation="when_required",
                      response_checksum_validation="when_required"))


def run(args, env, secret=None):
    subprocess.run(args, input=secret, check=True, timeout=240,
                   env={"PATH": "/usr/bin:/bin", "LANG": "C", **env},
                   stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").digest()


def backup():
    stage = "config"
    try:
        os.umask(0o077)
        db = database_env()
        bucket = required("R2_BUCKET_NAME")
        if bucket != "teacher-hub-backups":
            raise ValueError("R2_BUCKET_NAME")
        password = required("BACKUP_ENCRYPTION_PASSPHRASE").encode()
        if len(password) < 20:
            raise ValueError("BACKUP_ENCRYPTION_PASSPHRASE")
        client = storage()
        key = datetime.now(timezone.utc).strftime("teacher-hub/%Y/%m/%d/%H%M%SZ-")
        key += uuid.uuid4().hex + ".dump.gpg"
        with tempfile.TemporaryDirectory() as work:
            plain = Path(work, "db.dump")
            cipher = Path(work, "backup.gpg")
            home = {"GNUPGHOME": work}
            gpg = ["gpg", "--batch", "--pinentry-mode", "loopback", "--no-symkey-cache",
                   "--passphrase-fd", "0"]
            stage = "pg_dump"
            run(["pg_dump", "-Fc", "--no-owner", "--no-privileges", "--no-password",
                 "--lock-wait-timeout=30s", "--file", plain], db)
            original = digest(plain)
            stage = "encrypt"
            run(gpg + ["--cipher-algo", "AES256", "--s2k-mode", "3", "--s2k-count", "65011712",
                       "--s2k-digest-algo", "SHA512", "--compress-algo", "none",
                       "--output", cipher, "--symmetric", plain], home, password)
            plain.unlink()
            encrypted = digest(cipher)
            stage = "r2_put"
            client.upload_file(str(cipher), bucket, key)
            cipher.unlink()
            stage = "r2_get"
            client.download_file(bucket, key, str(cipher))
            if digest(cipher) != encrypted:
                raise ValueError("download")
            stage = "decrypt"
            run(gpg + ["--output", plain, "--decrypt", cipher], home, password)
            if digest(plain) != original:
                raise ValueError("roundtrip")
            stage = "pg_restore"
            run(["pg_restore", "--no-owner", "--no-privileges", "--file=/dev/null", plain], {})
            print(f"backup_ok object={key} bytes={cipher.stat().st_size} download=ok decrypt=ok pg_restore=ok")
        return 0
    except Exception as exc:
        reason = type(exc).__name__
        if isinstance(exc, ClientError):
            reason = "HTTP_" + str(exc.response.get("ResponseMetadata", {}).get("HTTPStatusCode", 0))
        elif isinstance(exc, subprocess.CalledProcessError):
            reason = "exit_" + str(exc.returncode)
            for marker in ["permission denied", "authentication failed", "could not translate",
                           "connection refused", "timeout", "server version mismatch", "SSL required"]:
                if marker.encode() in exc.stderr:
                    reason = marker.replace(" ", "_")
                    break
        elif stage == "config" and str(exc) in {
                "DATABASE_URL", "R2_BUCKET_NAME", "R2_ENDPOINT", "R2_ACCESS_KEY_ID",
                "R2_SECRET_ACCESS_KEY", "BACKUP_ENCRYPTION_PASSPHRASE"}:
            reason = "invalid_" + str(exc)
        print(f"backup_error stage={stage} reason={reason}", file=sys.stderr)
        return 1


def notify(status):
    """Só o resultado sai da Railway. Não seguir redirecionamentos nem enviar logs."""
    target = os.environ.get("HEALTHCHECKS_URL", "")
    match = re.fullmatch(r"https://hc-ping\.com/([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})/?", target)
    if not match:
        print("monitor_error invalid_config", file=sys.stderr)
        return False
    path = "/" + match[1] + ("/fail" if status else "")
    for delay in (0, 2, 5):
        if delay:
            time.sleep(delay)
        connection = http.client.HTTPSConnection("hc-ping.com", timeout=6)
        try:
            connection.request("POST", path, body=b"")
            response = connection.getresponse()
            if response.status == 200:
                print("monitor_ok signal=" + ("failure" if status else "success"))
                return True
        except (OSError, http.client.HTTPException):
            pass
        finally:
            connection.close()
    print("monitor_error delivery", file=sys.stderr)
    return False


if __name__ == "__main__":
    result = backup()
    delivered = notify(result)
    sys.exit(result if delivered else 1)
