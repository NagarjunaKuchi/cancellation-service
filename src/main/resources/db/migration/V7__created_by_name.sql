-- Readable name next to the created_by user id (the id stays as it is). Cases are created by the reporter, so existing rows take the reporter's name.
ALTER TABLE cs_case ADD COLUMN created_by_name varchar(200);
UPDATE cs_case SET created_by_name = reporter_name WHERE created_by = reporter_id;
