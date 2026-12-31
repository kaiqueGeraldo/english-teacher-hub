FROM debian:trixie-slim
RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates postgresql-client-17 python3-boto3 gpg gpg-agent \
    && rm -rf /var/lib/apt/lists/*
COPY backup.py /opt/backup.py
USER 10001:10001
ENTRYPOINT ["timeout", "-k", "15s", "15m", "python3", "-I", "-u", "/opt/backup.py"]
