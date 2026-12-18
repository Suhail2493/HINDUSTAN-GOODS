-- ============================================================================
-- V2__seed_defaults.sql
-- Seed RBAC roles, default store settings (Prepaid-Only), and homepage sections
-- ============================================================================

INSERT INTO roles (name, description) VALUES
    ('CUSTOMER', 'Standard storefront customer'),
    ('SUPER_ADMIN', 'Full system access including role management and settings'),
    ('ADMIN', 'Store administrator with full operational access'),
    ('INVENTORY_MANAGER', 'Manage products, categories, media, and stock'),
    ('ORDER_MANAGER', 'Manage orders, shipments, returns, and refunds'),
    ('CUSTOMER_SUPPORT', 'View customers, orders, and moderate reviews');

INSERT INTO store_settings (setting_key, setting_value) VALUES
    ('store.name', 'Hindustan Goods'),
    ('store.tagline', 'Curated Everyday Essentials'),
    ('store.support_email', 'support@hindustangoods.com'),
    ('store.support_phone', '+91 98765 43210'),
    ('store.address', '42 Residency Road, Bengaluru, Karnataka 560025, India'),
    ('store.logo_url', ''),
    ('store.logo_object_key', ''),
    ('store.currency', 'INR'),
    ('shipping.flat_rate', '99.00'),
    ('shipping.free_threshold', '1499.00'),
    ('shipping.estimated_days', '3-5 business days'),
    ('tax.default_rate_percent', '18.00'),
    ('tax.included_in_price', 'true'),
    ('social.instagram', 'https://instagram.com/hindustangoods'),
    ('social.twitter', 'https://x.com/hindustangoods'),
    ('policy.shipping', 'All prepaid orders dispatch within 24-48 business hours with live courier tracking.'),
    ('policy.returns', 'Eligible items may be returned within 7 days of delivery for a full refund to your original prepaid payment method.'),
    ('policy.privacy', 'We protect your personal data and never store payment card or UPI credentials on our servers.');

INSERT INTO homepage_sections (section_key, title, subtitle, display_order, max_items, active) VALUES
    ('TRENDING', 'Trending Now', 'Most loved products this week', 1, 8, TRUE),
    ('BESTSELLER', 'Best Sellers', 'Customer favorites with top ratings', 2, 8, TRUE),
    ('NEW_ARRIVAL', 'New Arrivals', 'Fresh additions to our collection', 3, 8, TRUE),
    ('DISCOUNTED', 'Special Offers', 'Limited-time savings on curated picks', 4, 8, TRUE),
    ('RECOMMENDED', 'Recommended For You', 'Handpicked quality essentials', 5, 8, TRUE);
