CREATE TABLE IF NOT EXISTS product (
    id    VARCHAR(32) PRIMARY KEY,
    stock INT         NOT NULL
);

CREATE TABLE IF NOT EXISTS orders (
    id         VARCHAR(32) PRIMARY KEY,
    product_id VARCHAR(32) NOT NULL,
    qty        INT         NOT NULL,
    status     VARCHAR(16) NOT NULL
);
