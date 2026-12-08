"""
nexPLM - AWS Lambda "plm-validar-cadastro" (Python 3)

Gatilho: Amazon API Gateway (HTTP API) -> POST /plm-validar-cadastro
Quem chama: o backend Spring Boot na EC2, antes de gravar um usuário no RDS
            (tela "Criar conta", cadastro feito pelo ADM, edição de perfil e
            redefinição de senha).

Regras de negócio aplicadas:
  - nome de usuário, nome completo e e-mail obrigatórios
  - e-mail em formato válido
  - telefone, se informado, com 10 a 13 dígitos
  - departamento e perfil precisam existir
  - ADM geral só no departamento Administrativo (e vice-versa)
  - Compras e Marketing só aceitam o perfil Gerente
  - Colaborador só em P&D ou Produção
  - senha, se informada: mínimo 8 caracteres, com letras e números

Resposta:
  200 {"valido": true,  "erros": []}
  400 {"valido": false, "erros": ["mensagem 1", "mensagem 2"]}

Permissões (IAM): apenas AWSLambdaBasicExecutionRole (gravar logs no
CloudWatch). A função não acessa nenhum outro recurso da AWS.
"""
import base64
import json
import logging
import re

logger = logging.getLogger()
logger.setLevel(logging.INFO)

DEPARTAMENTOS = {"Administrativo", "P&D", "Produção", "Compras", "Marketing"}
PERFIS = {"Colaborador", "Gerente", "ADM geral"}
EMAIL_RE = re.compile(r"^[^@\s]+@[^@\s]+$")


def validar(dados):
    erros = []
    username = str(dados.get("username") or "").strip()
    nome = str(dados.get("name") or "").strip()
    email = str(dados.get("email") or "").strip()
    telefone = str(dados.get("phone") or "").strip()
    departamento = str(dados.get("department") or "").strip()
    perfil = str(dados.get("profile") or "").strip()
    senha = dados.get("password")

    if not username:
        erros.append("Informe o nome de usuário.")
    elif len(username) > 60:
        erros.append("O nome de usuário deve ter no máximo 60 caracteres.")

    if not nome:
        erros.append("Informe o nome completo.")

    if not email or not EMAIL_RE.match(email):
        erros.append("Informe um e-mail válido.")

    if telefone:
        digitos = re.sub(r"\D", "", telefone)
        if not 10 <= len(digitos) <= 13:
            erros.append("O telefone deve ter DDD e número (10 a 13 dígitos).")

    if departamento not in DEPARTAMENTOS:
        erros.append("Selecione um departamento válido.")
    if perfil not in PERFIS:
        erros.append("Selecione um perfil válido.")

    if (perfil == "ADM geral") != (departamento == "Administrativo"):
        erros.append("O perfil ADM geral pertence somente ao departamento Administrativo.")
    if departamento in ("Compras", "Marketing") and perfil != "Gerente":
        erros.append("Nos departamentos de Compras e Marketing, o perfil deve ser Gerente.")
    if perfil == "Colaborador" and departamento not in ("P&D", "Produção"):
        erros.append("O perfil Colaborador existe somente em P&D e Produção.")

    if senha is not None and senha != "":
        senha = str(senha)
        if len(senha) < 8:
            erros.append("A senha precisa ter pelo menos 8 caracteres.")
        elif not (re.search(r"[A-Za-z]", senha) and re.search(r"\d", senha)):
            erros.append("A senha precisa ter letras e números.")

    return erros


def resposta(status, corpo):
    return {
        "statusCode": status,
        "headers": {"Content-Type": "application/json; charset=utf-8"},
        "body": json.dumps(corpo, ensure_ascii=False),
    }


def lambda_handler(event, context):
    # Chamado pelo API Gateway: os dados vêm em event["body"] (texto JSON).
    # Teste pelo console da Lambda: os dados podem vir direto no event.
    if isinstance(event, dict) and "body" in event:
        corpo = event.get("body") or "{}"
        if event.get("isBase64Encoded"):
            corpo = base64.b64decode(corpo).decode("utf-8")
        try:
            dados = json.loads(corpo) if isinstance(corpo, str) else corpo
        except json.JSONDecodeError:
            return resposta(400, {"valido": False, "erros": ["Corpo da requisição não é um JSON válido."]})
    else:
        dados = event or {}

    if not isinstance(dados, dict):
        return resposta(400, {"valido": False, "erros": ["Formato de dados inválido."]})

    erros = validar(dados)
    # Log no CloudWatch (sem a senha)
    logger.info(json.dumps({
        "email": dados.get("email"),
        "departamento": dados.get("department"),
        "perfil": dados.get("profile"),
        "valido": not erros,
        "erros": erros,
    }, ensure_ascii=False))

    if erros:
        return resposta(400, {"valido": False, "erros": erros})
    return resposta(200, {"valido": True, "erros": []})
