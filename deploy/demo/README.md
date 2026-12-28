# Demonstração pública

Um servidor Ubuntu com Docker (pensado para o ARM sempre gratuito da Oracle: 2 OCPU, 12 GB).
Só o site, o login e os arquivos ficam expostos, com HTTPS. SEFAZ e Receita são sempre simuladas.

## No painel da Oracle

1. Crie a instância: imagem Ubuntu, forma `VM.Standard.A1.Flex` com 2 OCPU e 12 GB, com a sua chave SSH.
2. Na rede da instância (Security List), libere entrada TCP nas portas 80 e 443.

## No servidor

```bash
sudo apt-get update && sudo apt-get install -y git python3
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER && newgrp docker
# A imagem Ubuntu da Oracle também bloqueia as portas por dentro.
sudo iptables -I INPUT -p tcp -m multiport --dports 80,443 -j ACCEPT && sudo netfilter-persistent save

git clone https://github.com/Azbito/razao.git && cd razao   # repositório privado: use um token ou deploy key
deploy/demo/up.sh
```

A primeira subida compila tudo e demora. O endereço aparece no fim.

## Limpar toda noite

Os visitantes entram como administrador e mexem nos dados:

```bash
(crontab -l 2>/dev/null; echo "0 4 * * * $HOME/razao/deploy/demo/reset.sh >> $HOME/reset.log 2>&1") | crontab -
```

As senhas geradas ficam em `deploy/demo/.env`, só no servidor. Guarde uma cópia.
