# Hindustan Goods — Full-Stack Prepaid E-Commerce Platform

A production-ready, mobile-first full-stack e-commerce platform built with **Next.js (App Router, TypeScript, Tailwind CSS)**, **Java 21 + Spring Boot 3**, **MySQL 8 + Flyway**, **Google Cloud Storage (GCS)** for all media assets, and **Razorpay (Strict Prepaid Only — Zero Cash on Delivery)**.

---

## 1. Key Features

- **Customer Storefront**:
  - Server-rendered Homepage (dynamic CMS banners, featured categories, trending, bestsellers, new arrivals, discounted & recommended products, testimonials, newsletter).
  - Catalog & Search (`/products`, `/category/[slug]`) with autocomplete suggestions, highlighting, multi-facet filters (category, subcategory, brand, price range, rating, stock, on-sale), sorting, and pagination.
  - Product Details (`/products/[slug]`) with responsive image & video gallery, hover zoom, fullscreen lightbox, variant-specific galleries, specifications, wishlist, verified-purchase reviews, related products, and recently viewed items.
  - Customer Account Dashboard (`/account`) with profile, password change, saved addresses, order history, live shipment tracking, retry payment, return requests, and refund history.
- **Strict Prepaid-Only Payments (Razorpay)**:
  - **Cash on Delivery (COD) does not exist** anywhere in the UI, APIs, database constraints, or admin settings.
  - Backend-computed pricing, stock reservation during checkout, HMAC-SHA256 payment signature verification, idempotent webhook processing, automatic stock release on expired reservations, retry-payment flow, and Razorpay refund initiation.
- **Google Cloud Storage (GCS) Media Architecture**:
  - Exclusive object storage for product images/videos, variant galleries, category images, homepage banners, review photos, and store logo.
  - Magic-byte + MIME + extension validation, automatic image thumbnail generation, unique object keys, cache headers, and safe cleanup on deletion.
- **Separate Responsive Admin Dashboard (`/admin`)**:
  - Role-based access control (`SUPER_ADMIN`, `ADMIN`, `INVENTORY_MANAGER`, `ORDER_MANAGER`, `CUSTOMER_SUPPORT`) + immutable audit logs.
  - **Advanced Multi-Media Uploader**: select/drag-and-drop 10+ images & MP4/WebM videos, individual & overall progress bars, cancel/retry, drag-and-drop + touch-friendly gallery reordering, primary image toggle, replace, delete, and variant linking.
  - Analytics overview (strictly from verified `PAID` payments), CSV report exports (`sales`, `orders`, `payments`, `products`, `customers`, `inventory`), order fulfillment & courier tracking, coupons, shipping config, review moderation, and CMS management.
- **SEO & Accessibility**:
  - SSR product & category pages with unique meta titles, descriptions, canonical URLs, OpenGraph, Twitter cards, JSON-LD (`Product`, `BreadcrumbList`, `Organization`), dynamic `sitemap.xml`, and `robots.txt` blocking `/admin`, `/account`, `/cart`, `/checkout`, `/login`, and `/register`.

---

## 2. Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Frontend** | Next.js 15 (App Router), React 19, TypeScript, Tailwind CSS, Lucide React, React Hook Form, Zod, TanStack Query |
| **Backend** | Java 21, Spring Boot 3.4, Spring Web, Spring Data JPA, Spring Security (JWT + Rotating Refresh Tokens), Bean Validation, Spring Mail, Actuator, Flyway, Bucket4j, SpringDoc OpenAPI |
| **Database** | MySQL 8 with Flyway versioned migrations |
| **Payments** | Razorpay Java SDK & Checkout JS (Prepaid Only: UPI, Cards, NetBanking) |
| **Media Storage** | Google Cloud Storage (`com.google.cloud:google-cloud-storage`) + Thumbnailator |
| **Deployment** | Vercel (Frontend) + Render (Backend Docker/Maven) + Managed MySQL 8 + GCS |

---

## 3. Database ER Diagram

```mermaid
erDiagram
    users ||--o{ user_roles : has
    roles ||--o{ user_roles : grants
    users ||--o{ refresh_tokens : owns
    users ||--o{ addresses : saves
    users ||--o| carts : owns
    users ||--o| wishlists : owns
    users ||--o{ orders : places
    users ||--o{ reviews : writes

    categories ||--o{ categories : subcategories
    categories ||--o{ products : categorizes
    products ||--o{ product_variants : defines
    products ||--o{ product_media : stores_gcs_media
    product_variants ||--o{ product_media : variant_gallery
    products ||--o{ inventory : tracks
    inventory ||--o{ inventory_transactions : ledger

    orders ||--o{ order_items : contains
    orders ||--o{ payments : paid_via_razorpay
    payments ||--o{ refunds : refunded_by
    orders ||--o| shipments : tracked_by
    orders ||--o{ returns : return_request
    coupons ||--o{ coupon_usage : applied
    reviews ||--o{ review_images : attaches
```

---

## 4. Local Development Setup

### Prerequisites
- Java 21+
- MySQL 8.0
- Node.js 20+ & npm 10+
- Razorpay Test Mode Keys (`rzp_test_...`)
- Google Cloud Storage Bucket & Service Account

### Step 1: Database Setup (MySQL 8)
Create the database (or allow `createDatabaseIfNotExist=true` in `dev` profile):
```sql
CREATE DATABASE IF NOT EXISTS ecommerce_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```
Flyway automatically runs `V1__initial_schema.sql` and `V2__seed_defaults.sql` on startup.

### Step 2: Backend Setup
1. Copy `backend/.env.example` to `backend/.env` (never commit `.env`).
2. Configure required environment variables:
   - `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
   - `JWT_SECRET` (64+ char secret)
   - `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`
   - `GCS_PROJECT_ID`, `GCS_BUCKET_NAME`, `GCS_PUBLIC_BASE_URL`, `GCS_CREDENTIALS_JSON` (or `GOOGLE_APPLICATION_CREDENTIALS`)
   - `ADMIN_BOOTSTRAP_EMAIL`, `ADMIN_BOOTSTRAP_PASSWORD` (creates the initial `SUPER_ADMIN` account on first boot)
3. Run tests & start backend:
```bash
cd backend
./mvnw test
./mvnw spring-boot:run
```
Swagger UI (dev): `http://localhost:8080/swagger-ui.html`  
Health Check: `http://localhost:8080/api/v1/health`

### Step 3: Frontend Setup
1. Copy `frontend/.env.example` to `frontend/.env.local`.
2. Set `NEXT_PUBLIC_API_URL=http://localhost:8080/api/v1` and `NEXT_PUBLIC_RAZORPAY_KEY_ID=rzp_test_...`.
3. Install, test, and run:
```bash
cd frontend
npm install
npm test
npm run dev
```
Storefront: `http://localhost:3000`  
Admin Dashboard: `http://localhost:3000/admin`

---

## 5. Google Cloud Storage (GCS) Setup & Connecting to Render

1. **Create Bucket**:
   - In Google Cloud Console -> Cloud Storage -> Create Bucket (e.g. `hindustan-goods-media-prod`).
   - Access Control: **Uniform** bucket-level access.
   - Public read access (for product/category/banner images): grant `Storage Object Viewer` to `allUsers` (read-only! Never grant public write).
2. **Configure Bucket CORS** (if using signed browser uploads):
   ```json
   [
     {
       "origin": ["https://your-vercel-domain.vercel.app", "http://localhost:3000"],
       "method": ["GET", "PUT", "HEAD"],
       "responseHeader": ["Content-Type", "ETag"],
       "maxAgeSeconds": 3600
     }
   ]
   ```
3. **Create Service Account**:
   - IAM & Admin -> Service Accounts -> Create Service Account (e.g. `ecommerce-media-backend`).
   - Grant role: **Storage Object Admin** scoped to your media bucket.
   - Create JSON Key -> download locally (DO NOT commit to Git).
4. **Configure on Render**:
   - Base64-encode or paste the raw JSON key into Render environment variable `GCS_CREDENTIALS_JSON`.
   - Set `GCS_PROJECT_ID`, `GCS_BUCKET_NAME`, and `GCS_PUBLIC_BASE_URL=https://storage.googleapis.com/<your-bucket>`.

---

## 6. Razorpay Test Setup

1. Create a Razorpay account and switch to **Test Mode**.
2. Generate Test API Keys (`Key ID` and `Key Secret`) and set `RAZORPAY_KEY_ID` / `RAZORPAY_KEY_SECRET` on Render and `NEXT_PUBLIC_RAZORPAY_KEY_ID` on Vercel.
3. Configure a Webhook pointing to `https://<your-render-backend>/api/v1/payments/webhook` subscribed to:
   - `payment.captured`
   - `order.paid`
   - `payment.failed`
   - `refund.processed`
4. Set `RAZORPAY_WEBHOOK_SECRET` on Render.

---

## 7. Production Deployment (Render + Managed MySQL + Vercel)

### Managed MySQL 8
- Provision a persistent managed MySQL 8 database (e.g. Aiven, PlanetScale/AWS RDS, DigitalOcean Managed MySQL) with TLS enabled.
- Set `DB_URL=jdbc:mysql://<host>:<port>/<db>?useSSL=true&requireSSL=true&serverTimezone=UTC`.

### Backend on Render
- Blueprint `render.yaml` deploys `backend/Dockerfile` (Java 21 + Maven build).
- Binds automatically to Render's `PORT` env var.
- Configure `SPRING_PROFILES_ACTIVE=prod`, `APP_FRONTEND_URL=https://your-app.vercel.app`, DB, JWT, GCS, Razorpay, and SMTP variables.

### Frontend on Vercel
- Set Root Directory to `frontend`.
- Set `NEXT_PUBLIC_API_URL=https://your-render-backend.onrender.com/api/v1`, `NEXT_PUBLIC_SITE_URL=https://your-app.vercel.app`, `NEXT_PUBLIC_RAZORPAY_KEY_ID`.

---

## 8. Key API Endpoints Summary

- **Auth**: `POST /api/v1/auth/register`, `/login`, `/refresh`, `/logout`, `/verify-email`, `/forgot-password`, `/reset-password`
- **Catalog & Search**: `GET /api/v1/products`, `/products/suggestions`, `/products/{slug}`, `/categories`, `/categories/{slug}`, `GET /api/v1/cms/homepage`
- **Cart & Account**: `/api/v1/cart/**`, `/api/v1/account/profile`, `/addresses`, `/wishlist`, `/orders`, `/returns`, `/refunds`
- **Prepaid Checkout & Razorpay**: `POST /api/v1/checkout/create-order`, `/checkout/orders/{orderNumber}/retry-payment`, `POST /api/v1/payments/verify`, `/payments/fail`, `/payments/webhook`
- **Admin (`/api/v1/admin/**`)**:
  - `products` + `products/{id}/media` (single, batch, signed-upload, reorder, primary, replace, variant link, delete)
  - `categories`, `inventory`, `orders`, `returns`, `customers`, `reviews`, `coupons`, `shipping/config`, `cms/banners`, `cms/sections`, `analytics/overview`, `reports/export`, `settings`, `audit-logs`

---

## 9. Troubleshooting

- **Flyway fails on startup**: Verify MySQL 8 credentials and that `DB_URL` points to an empty or Flyway-managed schema (`ddl-auto: validate`).
- **CORS errors in browser**: Confirm `APP_FRONTEND_URL` on Render exactly matches your Vercel origin (no trailing slash).
- **Media upload fails**: Verify `GCS_BUCKET_NAME`, `GCS_CREDENTIALS_JSON`, and that the service account has `storage.objects.create` and `storage.objects.delete` permissions.
- **Razorpay signature error**: Ensure `RAZORPAY_KEY_SECRET` matches `NEXT_PUBLIC_RAZORPAY_KEY_ID` from the same Razorpay mode (Test vs Live).
