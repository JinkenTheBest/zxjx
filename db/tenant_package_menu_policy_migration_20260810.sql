-- SEC-TENANT-MENU-P1-001-A
-- Normalize every non-system tenant package to the active project tree while
-- removing the confirmed platform trees. Re-running this file is a no-op.

SET @tenant_package_menu_policy_old_group_concat_max_len = @@SESSION.group_concat_max_len;
SET SESSION group_concat_max_len = 65535;

DROP PROCEDURE IF EXISTS tenant_package_menu_policy_migration_20260810;
DELIMITER $$
CREATE PROCEDURE tenant_package_menu_policy_migration_20260810()
BEGIN
    DECLARE finished BOOLEAN DEFAULT FALSE;
    DECLARE current_package_id BIGINT;
    DECLARE current_menu_ids LONGTEXT;
    DECLARE normalized_menu_ids LONGTEXT;
    DECLARE package_cursor CURSOR FOR
        SELECT id
        FROM system_tenant_package
        WHERE deleted = b'0'
          AND id <> 0;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET finished = TRUE;

    IF EXISTS (
        SELECT 1
        FROM system_tenant_package
        WHERE deleted = b'0'
          AND id <> 0
          AND (menu_ids IS NULL OR JSON_VALID(menu_ids) = 0)
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'tenant package menu_ids contains invalid JSON';
    END IF;

    DROP TEMPORARY TABLE IF EXISTS tmp_tenant_package_active_menus;
    DROP TEMPORARY TABLE IF EXISTS tmp_tenant_package_project_menus;
    DROP TEMPORARY TABLE IF EXISTS tmp_tenant_package_platform_menus;
    DROP TEMPORARY TABLE IF EXISTS tmp_tenant_package_allowed_menus;

    CREATE TEMPORARY TABLE tmp_tenant_package_active_menus (
        menu_id BIGINT NOT NULL,
        parent_id BIGINT NOT NULL,
        PRIMARY KEY (menu_id)
    );
    INSERT INTO tmp_tenant_package_active_menus (menu_id, parent_id)
    WITH RECURSIVE active_menu_tree AS (
        SELECT id, parent_id
        FROM system_menu
        WHERE parent_id = 0
          AND status = 0
          AND deleted = b'0'
        UNION ALL
        SELECT child.id, child.parent_id
        FROM system_menu child
        INNER JOIN active_menu_tree parent ON parent.id = child.parent_id
        WHERE child.status = 0
          AND child.deleted = b'0'
    )
    SELECT id, parent_id
    FROM active_menu_tree;

    CREATE TEMPORARY TABLE tmp_tenant_package_project_menus (
        menu_id BIGINT NOT NULL,
        PRIMARY KEY (menu_id)
    );
    INSERT INTO tmp_tenant_package_project_menus (menu_id)
    WITH RECURSIVE project_menu_tree AS (
        SELECT id AS menu_id, parent_id
        FROM system_menu
        WHERE id = 7800
          AND status = 0
          AND deleted = b'0'
        UNION ALL
        SELECT child.id AS menu_id, child.parent_id
        FROM system_menu child
        INNER JOIN project_menu_tree parent ON parent.menu_id = child.parent_id
        WHERE child.status = 0
          AND child.deleted = b'0'
    )
    SELECT menu_id
    FROM project_menu_tree;

    CREATE TEMPORARY TABLE tmp_tenant_package_platform_menus (
        menu_id BIGINT NOT NULL,
        PRIMARY KEY (menu_id)
    );
    INSERT INTO tmp_tenant_package_platform_menus (menu_id)
    WITH RECURSIVE platform_menu_tree AS (
        SELECT id AS menu_id, parent_id
        FROM system_menu
        WHERE id IN (1138, 1225)
          AND status = 0
          AND deleted = b'0'
        UNION ALL
        SELECT child.id AS menu_id, child.parent_id
        FROM system_menu child
        INNER JOIN platform_menu_tree parent ON parent.menu_id = child.parent_id
        WHERE child.status = 0
          AND child.deleted = b'0'
    )
    SELECT menu_id
    FROM platform_menu_tree;

    CREATE TEMPORARY TABLE tmp_tenant_package_allowed_menus (
        menu_id BIGINT NOT NULL,
        PRIMARY KEY (menu_id)
    );

    OPEN package_cursor;
    package_loop: LOOP
        FETCH package_cursor INTO current_package_id;
        IF finished THEN
            LEAVE package_loop;
        END IF;

        SELECT menu_ids INTO current_menu_ids
        FROM system_tenant_package
        WHERE id = current_package_id;

        DELETE FROM tmp_tenant_package_allowed_menus;
        INSERT INTO tmp_tenant_package_allowed_menus (menu_id)
        SELECT DISTINCT requested.menu_id
        FROM JSON_TABLE(current_menu_ids, '$[*]' COLUMNS (
            menu_id BIGINT PATH '$'
        )) requested
        INNER JOIN tmp_tenant_package_active_menus active_menu
            ON active_menu.menu_id = requested.menu_id;

        INSERT IGNORE INTO tmp_tenant_package_allowed_menus (menu_id)
        SELECT menu_id
        FROM tmp_tenant_package_project_menus;

        DELETE allowed_menu
        FROM tmp_tenant_package_allowed_menus allowed_menu
        INNER JOIN tmp_tenant_package_platform_menus platform_menu
            ON platform_menu.menu_id = allowed_menu.menu_id;

        SELECT COALESCE(CONCAT('[', GROUP_CONCAT(menu_id ORDER BY menu_id SEPARATOR ','), ']'), '[]')
        INTO normalized_menu_ids
        FROM tmp_tenant_package_allowed_menus;

        IF NOT (current_menu_ids <=> normalized_menu_ids) THEN
            UPDATE system_tenant_package
            SET menu_ids = normalized_menu_ids,
                updater = 'system',
                update_time = CURRENT_TIMESTAMP
            WHERE id = current_package_id;
        END IF;

        UPDATE system_role_menu role_menu
        INNER JOIN system_role role_record
            ON role_record.id = role_menu.role_id
           AND role_record.tenant_id = role_menu.tenant_id
           AND role_record.deleted = b'0'
        INNER JOIN system_tenant tenant_record
            ON tenant_record.id = role_record.tenant_id
           AND tenant_record.package_id = current_package_id
           AND tenant_record.deleted = b'0'
        LEFT JOIN tmp_tenant_package_allowed_menus allowed_menu
            ON allowed_menu.menu_id = role_menu.menu_id
        SET role_menu.deleted = b'1',
            role_menu.updater = 'system',
            role_menu.update_time = CURRENT_TIMESTAMP
        WHERE role_menu.deleted = b'0'
          AND allowed_menu.menu_id IS NULL;
    END LOOP;
    CLOSE package_cursor;

    DROP TEMPORARY TABLE IF EXISTS tmp_tenant_package_allowed_menus;
    DROP TEMPORARY TABLE IF EXISTS tmp_tenant_package_platform_menus;
    DROP TEMPORARY TABLE IF EXISTS tmp_tenant_package_project_menus;
    DROP TEMPORARY TABLE IF EXISTS tmp_tenant_package_active_menus;
END$$
DELIMITER ;

CALL tenant_package_menu_policy_migration_20260810();
DROP PROCEDURE IF EXISTS tenant_package_menu_policy_migration_20260810;
SET SESSION group_concat_max_len = @tenant_package_menu_policy_old_group_concat_max_len;
