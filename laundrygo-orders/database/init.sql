-- LaundryGo sample data (init.sql). Running it drops and recreates laundrygo_db.
-- Stop the backend before running this file, start it again afterwards.
DROP DATABASE IF EXISTS laundrygo_db;
CREATE DATABASE laundrygo_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE laundrygo_db;

CREATE TABLE service_types (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(20) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL,
  price_per_kg INT NOT NULL,
  daily_capacity_kg INT NOT NULL
);

CREATE TABLE customers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  points INT NOT NULL DEFAULT 0
);

CREATE TABLE laundry_orders (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  customer_id BIGINT NOT NULL,
  service_type_id BIGINT NOT NULL,
  weight_kg INT NOT NULL,
  wash_date DATE NOT NULL,
  wash_fee INT NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'RECEIVED',
  reschedule_count INT NOT NULL DEFAULT 0,
  reschedule_fee INT NOT NULL DEFAULT 0,
  pickup_deadline DATE NULL,
  storage_fee INT NOT NULL DEFAULT 0,
  points_earned INT NOT NULL DEFAULT 0,
  picked_up_date DATE NULL,
  CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
  CONSTRAINT fk_orders_service_type FOREIGN KEY (service_type_id) REFERENCES service_types(id)
);

-- Default system date (LAUNDRYGO_TODAY): 2026-12-22

INSERT INTO service_types (id, code, name, price_per_kg, daily_capacity_kg) VALUES
  (1, 'WASH_FOLD', 'Wash and Fold', 20000, 30),
  (2, 'DRY_CLEAN', 'Dry Clean', 45000, 12),
  (3, 'BEDDING', 'Bedding', 30000, 20);

INSERT INTO customers (id, name, points) VALUES
  (1, 'Nguyen Thi Lan', 40),
  (2, 'Tran Van Hung', 12),
  (3, 'Le Minh Chau', 0),
  (4, 'Pham Quoc Dat', 25),
  (5, 'Vo Thu Trang', 8),
  (6, 'Dang Gia Bao', 60);

INSERT INTO laundry_orders (id, customer_id, service_type_id, weight_kg, wash_date, wash_fee, status, reschedule_count, reschedule_fee, pickup_deadline, storage_fee, points_earned, picked_up_date) VALUES
  ( 1, 1, 1,  5, '2026-12-22', 100000, 'RECEIVED', 0, 0, NULL, 0, 0, NULL),
  ( 2, 2, 2,  3, '2026-12-24', 135000, 'RECEIVED', 0, 0, NULL, 0, 0, NULL),
  ( 3, 3, 1,  6, '2026-12-21', 120000, 'RECEIVED', 0, 0, NULL, 0, 0, NULL),
  ( 4, 4, 3,  8, '2026-12-23', 240000, 'RECEIVED', 0, 0, NULL, 0, 0, NULL),
  ( 5, 5, 1,  4, '2026-12-25', 80000, 'RECEIVED', 0, 0, NULL, 0, 0, NULL),
  ( 6, 6, 2,  2, '2026-12-27', 90000, 'RECEIVED', 2, 12000, NULL, 0, 0, NULL),
  ( 7, 1, 3, 10, '2026-12-26', 300000, 'RECEIVED', 0, 0, NULL, 0, 0, NULL),
  ( 8, 2, 1, 12, '2026-12-27', 240000, 'RECEIVED', 0, 0, NULL, 0, 0, NULL),
  ( 9, 3, 1, 15, '2026-12-27', 300000, 'RECEIVED', 0, 0, NULL, 0, 0, NULL),
  (10, 4, 2,  5, '2026-12-25', 225000, 'CANCELLED', 0, 0, NULL, 0, 0, NULL),
  (11, 5, 2,  6, '2026-12-25', 270000, 'RECEIVED', 0, 0, NULL, 0, 0, NULL),
  (12, 6, 1,  7, '2026-12-20', 140000, 'READY', 0, 0, '2026-12-22', 0, 0, NULL),
  (13, 1, 2,  3, '2026-12-18', 135000, 'READY', 0, 0, '2026-12-20', 0, 0, NULL),
  (14, 2, 3,  6, '2026-12-16', 180000, 'READY', 0, 0, '2026-12-18', 0, 0, NULL),
  (15, 3, 1,  2, '2026-12-13', 40000, 'READY', 0, 0, '2026-12-15', 0, 0, NULL),
  (16, 4, 1,  8, '2026-12-23', 160000, 'RECEIVED', 1, 6000, NULL, 0, 0, NULL),
  (17, 5, 2,  4, '2026-12-10', 180000, 'PICKED_UP', 0, 0, '2026-12-12', 0, 18, '2026-12-12'),
  (18, 6, 1,  9, '2026-12-08', 180000, 'PICKED_UP', 0, 0, '2026-12-10', 33000, 0, '2026-12-14'),
  (19, 1, 3,  5, '2026-12-12', 150000, 'PICKED_UP', 0, 0, '2026-12-14', 0, 15, '2026-12-13'),
  (20, 2, 1,  3, '2026-12-15', 60000, 'PICKED_UP', 1, 6000, '2026-12-17', 15000, 0, '2026-12-19'),
  (21, 5, 2,  2, '2026-12-09', 90000, 'PICKED_UP', 0, 0, '2026-12-11', 0, 9, '2026-12-11'),
  (22, 6, 1,  4, '2026-12-05', 80000, 'PICKED_UP', 0, 0, '2026-12-07', 6000, 0, '2026-12-08');
