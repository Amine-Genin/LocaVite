CREATE TABLE vehicle_interactions (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    vehicle_id BIGINT REFERENCES vehicles(id) ON DELETE CASCADE,
    interaction_type VARCHAR(20) NOT NULL,
    category_id BIGINT,
    brand_id BIGINT,
    category_name VARCHAR(100),
    brand_name VARCHAR(100),
    city VARCHAR(100),
    price_min NUMERIC(12, 2),
    price_max NUMERIC(12, 2),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_vehicle_interactions_favorite
        UNIQUE (user_id, vehicle_id, interaction_type)
);

CREATE INDEX idx_vehicle_interactions_user_created
    ON vehicle_interactions (user_id, created_at DESC);
