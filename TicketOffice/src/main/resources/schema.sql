-- Схема базы TicketOffice. Выполняется при каждом старте программы:
-- IF NOT EXISTS не даёт пересоздать таблицы и стереть сохранённые данные.

-- Основная таблица: один покупатель = одна строка, email уникален
CREATE TABLE IF NOT EXISTS tickets (
    email            VARCHAR(255)     PRIMARY KEY,
    phone            VARCHAR(12)      NOT NULL,
    owner_name       VARCHAR(255)     NOT NULL,
    ticket_type      VARCHAR(20)      NOT NULL CHECK (ticket_type IN ('INDIVIDUAL', 'CORPORATE')),
    event_name       VARCHAR(255)     NOT NULL,
    zone_type        VARCHAR(20)      NOT NULL,
    base_cost        DOUBLE PRECISION NOT NULL CHECK (base_cost > 0),
    seats_count      INT              NOT NULL DEFAULT 1 CHECK (seats_count >= 1),
    promo_code       VARCHAR(20),
    promo_discount   DOUBLE PRECISION NOT NULL DEFAULT 0,
    promo_expiration DATE,
    balance          DOUBLE PRECISION NOT NULL DEFAULT 0,
    paid             BOOLEAN          NOT NULL DEFAULT FALSE
);

-- Дополнительные опции билета: связь «один ко многим» (у одного билета много опций)
CREATE TABLE IF NOT EXISTS ticket_options (
    id                INT AUTO_INCREMENT PRIMARY KEY,
    ticket_email      VARCHAR(255)     NOT NULL,
    option_code       VARCHAR(20)      NOT NULL,
    option_name       VARCHAR(255)     NOT NULL,
    option_cost       DOUBLE PRECISION NOT NULL,
    option_expiration DATE,
    CONSTRAINT fk_options_ticket FOREIGN KEY (ticket_email)
        REFERENCES tickets (email) ON DELETE CASCADE
);
