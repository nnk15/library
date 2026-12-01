-- Tạo database riêng cho stress-test / edge-case seed (tách khỏi DB dev 'library')
SELECT 'CREATE DATABASE library_stress'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'library_stress')\gexec
