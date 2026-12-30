#!/usr/bin/env bash
set -euo pipefail
# Minimal host firewall baseline for single-brand CinePlex production VPS.
ufw default deny incoming
ufw default allow outgoing
ufw allow OpenSSH
ufw allow 80/tcp
ufw allow 443/tcp
echo "Firewall rules staged (80, 443, SSH). Run 'ufw enable' manually after verifying SSH access."
