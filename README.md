# nexPLM – Projeto Integrador (CONUV – Projeto 3: AWS)

Sistema de gestão do ciclo de vida de produtos (ideias → projetos → produtos → receitas → testes → compras → marketing → liberação final) hospedado na AWS.

## Arquitetura

```
Navegador ──HTTP 80──► EC2 (sub-rede pública)
                         ├─ Nginx: front-end (index.html, pages/, css/, js/)
                         └─ Spring Boot :8080 (/api/...)
                               ├──► RDS MySQL :3306 (sub-rede privada)  – CRUD
                               ├──► S3 (IAM Role da EC2)                – logo e anexos
                               └──► API Gateway ──► Lambda (Python)      – validação de cadastro
```

| Serviço | Uso no projeto |
|---|---|
| VPC | `plm-vpc` com 2 sub-redes públicas e 2 privadas, Internet Gateway e tabelas de rotas |
| EC2 | Amazon Linux 2023 com Nginx (front, porta 80) e Spring Boot (back, porta 8080) |
| S3 | Logotipo e anexos das receitas (`receitas/`). Nenhuma mídia fica na EC2 |
| IAM | Role `plm-ec2-role` na EC2 (ler/listar o bucket, sem chaves no código) e role da Lambda só com logs |
| RDS | MySQL 8 em sub-rede privada, acessível somente pelo Security Group da EC2 |
| Lambda | `plm-validar-cadastro` (Python), chamada pelo API Gateway para validar cadastros de usuários |

## Estrutura do repositório

| Pasta | Conteúdo |
|---|---|
| `index.html`, `pages/`, `css/`, `js/` | Front-end |
| `backend/` | API REST em Java 17 / Spring Boot 3 (`schema.sql` cria as tabelas) |
| `lambda/lambda_function.py` | Código da função Lambda |
| `deploy/` | Script de instalação na EC2, configuração do Nginx, serviço systemd e política IAM |
| `midias-s3/` | Arquivos que devem ser enviados ao bucket S3 (não são publicados na EC2) |

## Endpoints da API

| Método | Rota | Operação |
|---|---|---|
| POST | `/api/auth/login` | Login |
| POST | `/api/auth/registrar` | Criar conta (valida na Lambda) |
| POST | `/api/auth/redefinir-senha` | Redefinir senha (valida na Lambda) |
| GET / POST / PUT / DELETE | `/api/usuarios` | CRUD de usuários |
| GET / POST / PUT / DELETE | `/api/registros` | CRUD dos registros do fluxo |
| GET | `/api/assets` | Lista o bucket S3 |
| GET | `/api/assets/{arquivo}` | Abre um arquivo do S3 (URL temporária) |
| POST | `/api/arquivos` | Envia anexo de receita para o S3 |
| GET | `/api/health` | Situação do backend e do banco |

## Instalação na EC2

```bash
sudo dnf install -y git
git clone https://github.com/vit0riars9/projetoIntegrador.git
cd projetoIntegrador
sudo bash deploy/instalar.sh
```

Login inicial: `admin@admin` / `123admin`.
