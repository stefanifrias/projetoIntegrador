-- ============================================================
-- nexPLM - modelagem do banco (MySQL 8 / Amazon RDS)
-- Executado automaticamente pelo Spring Boot ao iniciar.
-- ============================================================

-- Contas de acesso ao sistema
CREATE TABLE IF NOT EXISTS usuarios (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(60)  NOT NULL UNIQUE,
    nome          VARCHAR(120) NOT NULL,
    telefone      VARCHAR(30),
    email         VARCHAR(150) NOT NULL UNIQUE,
    departamento  VARCHAR(30)  NOT NULL,
    perfil        VARCHAR(30)  NOT NULL,
    senha_hash    VARCHAR(100) NOT NULL,
    criado_em     DATE         NOT NULL
);

-- Registros do fluxo PLM (ideias, projetos, produtos, receitas, testes,
-- compras, marketing, aprovações, liberações, usuários e lixeira).
-- As colunas principais ficam separadas para consulta e filtros;
-- os campos específicos de cada etapa ficam na coluna JSON "dados".
CREATE TABLE IF NOT EXISTS registros (
    id                VARCHAR(64)  PRIMARY KEY,
    modulo            VARCHAR(30)  NOT NULL,
    codigo            VARCHAR(30),
    status            VARCHAR(60),
    status_aprovacao  VARCHAR(60),
    departamento      VARCHAR(30),
    criado_por_email  VARCHAR(150),
    data_criacao      VARCHAR(10),
    dados             JSON         NOT NULL,
    criado_em         TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    atualizado_em     TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    INDEX idx_registros_modulo (modulo),
    INDEX idx_registros_departamento (departamento)
);
