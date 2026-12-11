CREATE TABLE users (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, email VARCHAR(254) NOT NULL UNIQUE,
  name VARCHAR(120) NOT NULL, password_hash VARCHAR(255) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE, token_version INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP

);
CREATE TABLE roles (name VARCHAR(20) PRIMARY KEY
);
INSERT INTO roles VALUES ('CUSTOMER'), ('ADMIN');
CREATE TABLE user_roles (user_id BIGINT, role_name VARCHAR(20), PRIMARY KEY(user_id,role_name),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (role_name) REFERENCES roles(name)
);
CREATE TABLE password_resets (token_hash CHAR(64) PRIMARY KEY,user_id BIGINT NOT NULL, expires_at TIMESTAMP NOT NULL, INDEX(user_id),
  FOREIGN KEY (user_id) REFERENCES users(id)
);
CREATE TABLE addresses (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL,
  recipient VARCHAR(120) NOT NULL, line VARCHAR(255) NOT NULL, city VARCHAR(100) NOT NULL,
  state VARCHAR(100) NOT NULL, postal VARCHAR(12) NOT NULL, phone VARCHAR(20) NOT NULL, INDEX(user_id),
  FOREIGN KEY (user_id) REFERENCES users(id)
);
CREATE TABLE categories (id BIGINT PRIMARY KEY AUTO_INCREMENT, name VARCHAR(80) NOT NULL UNIQUE
);
CREATE TABLE brands (id BIGINT PRIMARY KEY AUTO_INCREMENT, name VARCHAR(80) NOT NULL UNIQUE
);
CREATE TABLE products (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, category_id BIGINT NOT NULL,
  brand_id BIGINT NOT NULL, name VARCHAR(160) NOT NULL,
  description TEXT NOT NULL, specifications VARCHAR(1000) NOT NULL,
  product_type VARCHAR(80) NOT NULL, original_price DECIMAL(12,2) NOT NULL,
  price DECIMAL(12,2) NOT NULL, active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX(category_id,active,price), INDEX(brand_id,active), CHECK(price > 0 AND original_price >= price),
  FOREIGN KEY (category_id) REFERENCES categories(id),
  FOREIGN KEY (brand_id) REFERENCES brands(id)
);
CREATE TABLE product_images (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, product_id BIGINT NOT NULL,
  url VARCHAR(1000) NOT NULL, position INT NOT NULL, UNIQUE(product_id,position),
  FOREIGN KEY (product_id) REFERENCES products(id)
);
CREATE TABLE product_variants (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, product_id BIGINT NOT NULL,
  sku VARCHAR(60) NOT NULL UNIQUE, size VARCHAR(24) NOT NULL, color VARCHAR(40) NOT NULL,
  stock INT NOT NULL, active BOOLEAN NOT NULL DEFAULT TRUE, UNIQUE(product_id,size,color),
  CHECK(stock >= 0),
  FOREIGN KEY (product_id) REFERENCES products(id)
);
CREATE TABLE coupons (
  code VARCHAR(40) PRIMARY KEY, kind VARCHAR(10) NOT NULL, amount DECIMAL(12,2) NOT NULL,
  minimum DECIMAL(12,2) NOT NULL, maximum DECIMAL(12,2), expires_at TIMESTAMP NOT NULL,
  usage_limit INT NOT NULL, used INT NOT NULL DEFAULT 0, active BOOLEAN NOT NULL DEFAULT TRUE,
  CHECK(amount > 0 AND minimum >= 0 AND usage_limit > 0 AND used >= 0)

);
CREATE TABLE carts (user_id BIGINT PRIMARY KEY, coupon_code VARCHAR(40),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (coupon_code) REFERENCES coupons(code)
);
CREATE TABLE cart_items (
  user_id BIGINT, variant_id BIGINT,
  quantity INT NOT NULL, PRIMARY KEY(user_id,variant_id), CHECK(quantity BETWEEN 1 AND 99),
  FOREIGN KEY (user_id) REFERENCES carts(user_id),
  FOREIGN KEY (variant_id) REFERENCES product_variants(id)
);
CREATE TABLE wishlists (user_id BIGINT PRIMARY KEY,
  FOREIGN KEY (user_id) REFERENCES users(id)
);
CREATE TABLE wishlist_items (
  user_id BIGINT, product_id BIGINT,
  PRIMARY KEY(user_id,product_id),
  FOREIGN KEY (user_id) REFERENCES wishlists(user_id),
  FOREIGN KEY (product_id) REFERENCES products(id)
);
CREATE TABLE orders (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, number VARCHAR(40) NOT NULL UNIQUE,
  user_id BIGINT NOT NULL, request_key VARCHAR(64) NOT NULL,
  coupon_code VARCHAR(40), total DECIMAL(12,2) NOT NULL,
  address_snapshot VARCHAR(650) NOT NULL, status VARCHAR(24) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE(user_id,request_key), INDEX(status,created_at),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (coupon_code) REFERENCES coupons(code)
);
CREATE TABLE order_items (
  order_id BIGINT, variant_id BIGINT,
  name VARCHAR(160) NOT NULL, sku VARCHAR(60) NOT NULL, size VARCHAR(24) NOT NULL,
  color VARCHAR(40) NOT NULL, price DECIMAL(12,2) NOT NULL, quantity INT NOT NULL,
  PRIMARY KEY(order_id,variant_id),
  FOREIGN KEY (order_id) REFERENCES orders(id),
  FOREIGN KEY (variant_id) REFERENCES product_variants(id)
);
CREATE TABLE order_events (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, order_id BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, INDEX(order_id,id),
  FOREIGN KEY (order_id) REFERENCES orders(id)
);
CREATE TABLE payments (
  order_id BIGINT PRIMARY KEY, method VARCHAR(16) NOT NULL, status VARCHAR(22) NOT NULL,
  gateway_order VARCHAR(80) UNIQUE, transaction_id VARCHAR(80) UNIQUE, refund_id VARCHAR(80) UNIQUE,
  FOREIGN KEY (order_id) REFERENCES orders(id)
);
CREATE TABLE reviews (
  product_id BIGINT, user_id BIGINT,
  rating INT NOT NULL, body VARCHAR(1200) NOT NULL, visible BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(product_id,user_id), CHECK(rating BETWEEN 1 AND 5),
  FOREIGN KEY (product_id) REFERENCES products(id),
  FOREIGN KEY (user_id) REFERENCES users(id)
);
CREATE TABLE product_views (
  user_id BIGINT, product_id BIGINT,
  hits INT NOT NULL DEFAULT 1, viewed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(user_id,product_id), INDEX(product_id),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (product_id) REFERENCES products(id)
);
CREATE TABLE user_interactions (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL, kind VARCHAR(20) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, INDEX(user_id,created_at),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (product_id) REFERENCES products(id)
);
CREATE TABLE product_recommendations (
  product_id BIGINT, related_id BIGINT, weight INT NOT NULL,
  PRIMARY KEY(product_id,related_id), CHECK(product_id <> related_id),
  FOREIGN KEY (product_id) REFERENCES products(id),
  FOREIGN KEY (related_id) REFERENCES products(id)
);


