-- DESTRUCTIVE. Used by deploy.sh only when DROP_EXISTING=1. psql variable: dbname.
DROP DATABASE IF EXISTS :"dbname";
