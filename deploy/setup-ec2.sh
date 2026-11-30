#!/bin/bash
# =====================================================================
# Pedidos360 - Preparación de la instancia EC2 (Amazon Linux 2023)
# Instala Docker, Docker Compose, Java 17 y Git, y crea 4 GB de swap.
# Uso:  bash deploy/setup-ec2.sh      (después cerrar sesión SSH y volver a entrar)
# =====================================================================
set -e

sudo dnf update -y
sudo dnf install -y docker git java-17-amazon-corretto-devel

# Docker Compose (plugin)
sudo mkdir -p /usr/local/lib/docker/cli-plugins
sudo curl -sSL "https://github.com/docker/compose/releases/latest/download/docker-compose-linux-$(uname -m)" \
     -o /usr/local/lib/docker/cli-plugins/docker-compose
sudo chmod +x /usr/local/lib/docker/cli-plugins/docker-compose

sudo systemctl enable --now docker
sudo usermod -aG docker ec2-user

# Swap de 4 GB: Kafka + RabbitMQ + 5 microservicios necesitan memoria
if [ ! -f /swapfile ]; then
  sudo dd if=/dev/zero of=/swapfile bs=1M count=4096
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile
  sudo swapon /swapfile
  echo '/swapfile swap swap defaults 0 0' | sudo tee -a /etc/fstab
fi

echo ""
echo "Listo. Cierra la sesión SSH y vuelve a entrar para usar docker sin sudo."
