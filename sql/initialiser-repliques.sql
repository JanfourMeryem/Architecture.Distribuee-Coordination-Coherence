CREATE DATABASE IF NOT EXISTS replica_A;
CREATE DATABASE IF NOT EXISTS replica_B;

CREATE TABLE IF NOT EXISTS replica_A.user_profile (
    id INT PRIMARY KEY,
    name VARCHAR(100),
    email VARCHAR(100),
    version INT DEFAULT 0
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS replica_B.user_profile (
    id INT PRIMARY KEY,
    name VARCHAR(100),
    email VARCHAR(100),
    version INT DEFAULT 0
) ENGINE=InnoDB;

INSERT IGNORE INTO replica_A.user_profile (id, name, email, version)
VALUES (1, 'Alice', 'alice@mail.com', 1);

INSERT IGNORE INTO replica_B.user_profile (id, name, email, version)
VALUES (1, 'Alice', 'alice@mail.com', 1);
