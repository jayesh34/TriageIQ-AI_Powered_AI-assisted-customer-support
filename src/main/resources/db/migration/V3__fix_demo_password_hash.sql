UPDATE users
SET password_hash = left(password_hash, 60)
WHERE email IN (
    'client@acme.test',
    'agent@acme.test',
    'lead@acme.test',
    'admin@acme.test',
    'auditor@acme.test'
)
AND password_hash = '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi.';
