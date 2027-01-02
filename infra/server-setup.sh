#!/bin/bash
# 새 EC2가 처음 켜질 때 한 번 도는 준비. 만들 때 [고급 세부 정보] > [사용자 데이터]에 통째로 붙여 넣는다.
# Amazon Linux 2023, ARM(t4g)용. 비밀값은 여기에 적지 않는다. 쓰는 방법은 infra/README.md에 있다
set -euxo pipefail
dnf install -y docker git

# Amazon Linux 2023에는 Docker Compose가 없고 buildx도 오래될 수 있어서 직접 받는다. 받은 파일이 맞는지 확인한다
dir=/usr/local/lib/docker/cli-plugins
mkdir -p "$dir" /tmp/plugins
cd /tmp/plugins
compose=https://github.com/docker/compose/releases/download/v5.8.1
buildx=https://github.com/docker/buildx/releases/download/v0.39.1
curl -fsSLO "$compose/docker-compose-linux-aarch64"
curl -fsSLO "$compose/docker-compose-linux-aarch64.sha256"
curl -fsSLO "$buildx/buildx-v0.39.1.linux-arm64"
curl -fsSLO "$buildx/checksums.txt"
sha256sum -c docker-compose-linux-aarch64.sha256
grep 'buildx-v0.39.1.linux-arm64$' checksums.txt | sha256sum -c -
install -m 755 docker-compose-linux-aarch64 "$dir/docker-compose"
install -m 755 buildx-v0.39.1.linux-arm64 "$dir/docker-buildx"

# 이미지를 만들 때 메모리가 모자라지 않게 한다
if [ ! -f /swapfile ]; then
  dd if=/dev/zero of=/swapfile bs=1M count=2048
  chmod 600 /swapfile
  mkswap /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi
swapon -a

systemctl enable --now docker
