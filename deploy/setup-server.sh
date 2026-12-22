#!/usr/bin/env bash
# Prepares a new Ubuntu 24.04 server. Run once as root: setup-server.sh "<public SSH key of the deployment>"
set -euo pipefail
key=${1:?The public SSH key that GitHub Actions signs in with}
[[ $EUID == 0 ]] || { echo "Run as root" >&2; exit 1; }

export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get install -y -q ca-certificates curl age rclone ufw unattended-upgrades

# Docker from its own package source, because the network settings in compose.yml need version 27 or newer.
install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
# shellcheck source=/dev/null
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc]" \
    "https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
    >/etc/apt/sources.list.d/docker.list
apt-get update -q
apt-get install -y -q docker-ce docker-ce-cli containerd.io docker-compose-plugin

# Whoever may use Docker can do anything on the server, so this key is as good as the one for root.
id deploy >/dev/null 2>&1 || useradd --create-home --shell /bin/bash deploy
usermod -aG docker deploy
install -d -m 700 -o deploy -g deploy /home/deploy/.ssh /opt/elan
echo "$key" >/home/deploy/.ssh/authorized_keys
chown deploy:deploy /home/deploy/.ssh/authorized_keys
chmod 600 /home/deploy/.ssh/authorized_keys

ufw allow OpenSSH
ufw allow 80/tcp
ufw allow 443
ufw --force enable
printf 'APT::Periodic::Update-Package-Lists "1";\nAPT::Periodic::Unattended-Upgrade "1";\n' \
    >/etc/apt/apt.conf.d/20auto-upgrades

cat >/etc/systemd/system/elan-backup.service <<'UNIT'
[Unit]
Description=Encrypted copy of the ELAN database
After=docker.service

[Service]
Type=oneshot
User=deploy
ExecCondition=/usr/bin/grep -q "^ELAN_BACKUP_TARGET=." /opt/elan/.env
ExecStart=/opt/elan/backup.sh
UNIT
cat >/etc/systemd/system/elan-backup.timer <<'UNIT'
[Unit]
Description=Every night

[Timer]
OnCalendar=*-*-* 01:30:00 UTC
Persistent=true

[Install]
WantedBy=timers.target
UNIT
systemctl daemon-reload
systemctl enable --now elan-backup.timer

if grep -rqiE '^\s*PasswordAuthentication\s+yes' /etc/ssh/sshd_config /etc/ssh/sshd_config.d; then
    echo "This server still accepts passwords over SSH. Turn that off once your own key works."
fi
echo "Ready. Next: /opt/elan/.env, see deploy/README.md"
