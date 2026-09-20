-- MAT-131: preserve existing explicit mappings and store automatic input demands in drafts.
-- Apply once to ruoyi-vue-pro before starting the MAT-131 backend.
-- No existing business rows are updated or removed.
-- Existing output/sort and output/issue unique indexes remain unchanged.
-- Draft duplicate input demands are rejected by ProjectOutsourcingReceiptCommandValidator.
-- source_order_item_id remains populated after confirmation; one demand may split over many
-- source_issue_item_id values, so a unique output/order-item index would reject valid FIFO splits.
ALTER TABLE project_outsourcing_receipt_consumption_mapping
    ADD COLUMN source_order_item_id BIGINT NULL COMMENT 'Input order item for automatic FIFO demand' AFTER source_issue_item_id,
    MODIFY COLUMN source_issue_item_id BIGINT NULL;

-- Read-only verification after applying the migration.
SHOW COLUMNS FROM project_outsourcing_receipt_consumption_mapping;
SHOW INDEX FROM project_outsourcing_receipt_consumption_mapping;
