INSERT INTO tenants (id, name, slug) VALUES
    ('10000000-0000-0000-0000-000000000001', 'Acme Support', 'acme');

INSERT INTO users (id, tenant_id, email, password_hash, full_name, role) VALUES
    ('20000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001',
     'client@acme.test', '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi.', 'Demo Client', 'CLIENT'),
    ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001',
     'agent@acme.test', '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi.', 'Demo Agent', 'AGENT'),
    ('20000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001',
     'lead@acme.test', '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi.', 'Demo Lead', 'LEAD'),
    ('20000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000001',
     'admin@acme.test', '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi.', 'Demo Admin', 'ADMIN'),
    ('20000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000001',
     'auditor@acme.test', '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi.', 'Demo Auditor', 'AUDITOR');

INSERT INTO teams (id, tenant_id, name, category) VALUES
    ('30000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'Payments', 'PAYMENT'),
    ('30000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'Security', 'SECURITY'),
    ('30000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001', 'Refunds', 'REFUND'),
    ('30000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000001', 'Technical Support', 'TECHNICAL'),
    ('30000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000001', 'General Support', 'GENERAL');

INSERT INTO routing_rules (id, tenant_id, category, team_id) VALUES
    ('40000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'PAYMENT',
     '30000000-0000-0000-0000-000000000001'),
    ('40000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'SECURITY',
     '30000000-0000-0000-0000-000000000002'),
    ('40000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001', 'REFUND',
     '30000000-0000-0000-0000-000000000003'),
    ('40000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000001', 'TECHNICAL',
     '30000000-0000-0000-0000-000000000004'),
    ('40000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000001', 'GENERAL',
     '30000000-0000-0000-0000-000000000005');

INSERT INTO knowledge_docs (id, tenant_id, title, source_type, content) VALUES
    ('50000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'Password reset', 'FAQ',
     'Use Forgot Password from the sign-in page. Reset links expire after 30 minutes.'),
    ('50000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'Refund timeline', 'FAQ',
     'Approved refunds are normally processed in 5 to 7 business days.'),
    ('50000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001', 'Card decline help', 'FAQ',
     'Ask the customer to verify card details and available balance, then retry.'),
    ('50000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000001', 'Invoice download', 'FAQ',
     'Invoices can be downloaded from Billing > Invoices.'),
    ('50000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000001', 'Two-factor authentication', 'FAQ',
     'Use an authenticator app or backup codes to recover account access.'),
    ('50000000-0000-0000-0000-000000000006', '10000000-0000-0000-0000-000000000001', 'Suspicious activity', 'FAQ',
     'Reset the password, revoke sessions, and contact the security team.'),
    ('50000000-0000-0000-0000-000000000007', '10000000-0000-0000-0000-000000000001', 'Order status', 'FAQ',
     'Customers can track an order from Orders using the order reference.'),
    ('50000000-0000-0000-0000-000000000008', '10000000-0000-0000-0000-000000000001', 'Duplicate charge', 'FAQ',
     'Do not retry immediately. Verify the latest ledger status and raise a payment review.'),
    ('50000000-0000-0000-0000-000000000009', '10000000-0000-0000-0000-000000000001', 'Account deactivation', 'FAQ',
     'Account cancellation requires owner confirmation and is completed within 24 hours.'),
    ('50000000-0000-0000-0000-00000000000a', '10000000-0000-0000-0000-000000000001', 'Contact update', 'FAQ',
     'Update profile contact details under Account > Profile.');

INSERT INTO orders (id, tenant_id, order_ref, customer_ref, status, amount_minor, currency)
SELECT gen_random_uuid(),
       '10000000-0000-0000-0000-000000000001',
       'ORD-' || lpad(s::text, 4, '0'),
       'customer-01',
       CASE (s % 4) WHEN 0 THEN 'DELIVERED' WHEN 1 THEN 'SHIPPED' WHEN 2 THEN 'PROCESSING' ELSE 'CREATED' END,
       (10000 + s * 137),
       'INR'
FROM generate_series(1, 20) AS s;
