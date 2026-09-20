UPDATE `infra_file_config`
SET `master` = b'0';

UPDATE `infra_file_config`
SET `master` = b'1',
    `config` = JSON_SET(`config`, '$.domain', 'http://127.0.0.1:49080')
WHERE `id` = 4
  AND `storage` = 1
  AND `deleted` = b'0';
