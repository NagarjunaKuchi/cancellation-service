-- DESTRUCTIVE. Used by deploy.sh only when DROP_EXISTING=1. psql variable: appuser. (cs_reporting is shared with Superset and is not dropped.)
DROP ROLE IF EXISTS :"appuser";
