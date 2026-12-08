#!/bin/bash
# ==============================================================
# nexPLM - instalação na EC2 (Amazon Linux 2023)
# Uso (dentro da pasta do repositório):
#     sudo bash deploy/instalar.sh
# Pode ser executado de novo depois de um "git pull" para atualizar.
# ==============================================================
set -euo pipefail

if [ "$(id -u)" -ne 0 ]; then
  echo "Execute com sudo:  sudo bash deploy/instalar.sh"
  exit 1
fi

REPO_DIR="$(cd "$(dirname "$0")/.." && pwd)"
echo ""
echo "=== [1/6] Instalando Java 17, Maven, Nginx e cliente MySQL ==="
dnf install -y java-17-amazon-corretto-devel nginx mariadb105 git
dnf install -y maven-amazon-corretto17 || dnf install -y maven

echo ""
echo "=== [2/6] Criando memória extra (swap de 1 GB) para compilar ==="
if [ ! -f /swapfile ]; then
  dd if=/dev/zero of=/swapfile bs=1M count=1024 status=none
  chmod 600 /swapfile
  mkswap /swapfile >/dev/null
  swapon /swapfile
  echo '/swapfile swap swap defaults 0 0' >> /etc/fstab
else
  echo "Swap já existe."
fi

echo ""
echo "=== [3/6] Configuração (RDS, S3 e Lambda) ==="
if [ ! -f /etc/plm.env ]; then
  read -r -p "Endpoint do RDS (ex.: plm-db.xxxx.us-east-1.rds.amazonaws.com): " RDS_ENDPOINT
  read -r -p "Usuário do banco [admin]: " DB_USER;  DB_USER=${DB_USER:-admin}
  read -r -s -p "Senha do banco: " DB_PASSWORD; echo ""
  read -r -p "Nome do bucket S3: " S3_BUCKET
  read -r -p "Região da AWS [us-east-1]: " AWS_REGION; AWS_REGION=${AWS_REGION:-us-east-1}
  read -r -p "URL da Lambda no API Gateway (pode deixar vazio por enquanto): " LAMBDA_URL
  cat > /etc/plm.env <<EOF
DB_URL=jdbc:mysql://${RDS_ENDPOINT}:3306/plm?serverTimezone=UTC&characterEncoding=UTF-8
DB_USER=${DB_USER}
DB_PASSWORD=${DB_PASSWORD}
S3_BUCKET=${S3_BUCKET}
AWS_REGION=${AWS_REGION}
LAMBDA_VALIDATION_URL=${LAMBDA_URL}
EOF
  chmod 600 /etc/plm.env
  echo "Configuração salva em /etc/plm.env (para mudar depois: sudo nano /etc/plm.env)"
else
  echo "/etc/plm.env já existe, mantendo a configuração atual."
fi

echo ""
echo "=== [4/6] Compilando o backend (pode levar alguns minutos na 1ª vez) ==="
cd "$REPO_DIR/backend"
mvn -q -B -DskipTests package
mkdir -p /opt/plm
cp target/plm-backend.jar /opt/plm/plm-backend.jar
id plm >/dev/null 2>&1 || useradd --system --no-create-home --shell /sbin/nologin plm
cp "$REPO_DIR/deploy/plm-backend.service" /etc/systemd/system/plm-backend.service
systemctl daemon-reload
systemctl enable plm-backend >/dev/null
systemctl restart plm-backend

echo ""
echo "=== [5/6] Publicando o front-end no Nginx (porta 80) ==="
rm -rf /var/www/plm
mkdir -p /var/www/plm
cp -r "$REPO_DIR/index.html" "$REPO_DIR/pages" "$REPO_DIR/css" "$REPO_DIR/js" /var/www/plm/
cp "$REPO_DIR/deploy/nginx.conf" /etc/nginx/nginx.conf
nginx -t
systemctl enable nginx >/dev/null
systemctl restart nginx

echo ""
echo "=== [6/6] Testando o backend ==="
for i in $(seq 1 45); do
  if curl -fs http://127.0.0.1:8080/api/health >/dev/null; then break; fi
  sleep 2
done
if curl -fs http://127.0.0.1:8080/api/health; then
  echo ""
  TOKEN=$(curl -s -X PUT "http://169.254.169.254/latest/api/token" -H "X-aws-ec2-metadata-token-ttl-seconds: 60" || true)
  IP=$(curl -s -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/public-ipv4 || true)
  echo ""
  echo "=============================================="
  echo " PRONTO! Abra no navegador:  http://${IP}"
  echo " Login inicial: admin@admin / 123admin"
  echo "=============================================="
else
  echo ""
  echo "O backend não respondeu. Veja o erro com:"
  echo "   sudo journalctl -u plm-backend -n 80 --no-pager"
  exit 1
fi
