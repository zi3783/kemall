alter table fulfillment_order drop index uk_tenant_order, ADD KEY idx_tenant_order (tenant_id, order_id);
