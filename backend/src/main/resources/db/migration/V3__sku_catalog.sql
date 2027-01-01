CREATE TABLE skus (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    sku_code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    price DECIMAL(12, 2) NOT NULL,
    reference_weight_gram DECIMAL(8, 2) NOT NULL,
    weight_tolerance_gram DECIMAL(8, 2) NOT NULL DEFAULT 15.00,
    ai_class_id INT NULL UNIQUE,
    ai_class_label VARCHAR(64) NOT NULL UNIQUE,
    ai_model_version VARCHAR(32) NULL,
    min_confidence DOUBLE NOT NULL DEFAULT 0.55,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    description VARCHAR(500) NULL,
    image_url VARCHAR(500) NULL
);

INSERT INTO skus (sku_code, name, price, reference_weight_gram, weight_tolerance_gram, ai_class_id, ai_class_label, ai_model_version, min_confidence, status, description)
VALUES
    ('PEPSI', 'Pepsi Can 330ml', 10000.00, 350.00, 15.00, 0, 'PEPSI', 'v1.0', 0.55, 'ACTIVE', 'Default SKU matching YOLO class 0'),
    ('COCA', 'Coca-Cola Can 330ml', 10000.00, 350.00, 15.00, 1, 'COCA', 'v1.0', 0.55, 'ACTIVE', 'Default SKU matching YOLO class 1'),
    ('SKU3', 'SKU 3 (TBD)', 12000.00, 330.00, 15.00, 2, 'SKU3', 'v1.0', 0.55, 'DRAFT', 'Placeholder matching YOLO class 2');
