-- Base del esquema. No define tablas de negocio: cada dominio agrega las suyas en su parte.
-- citext: comparacion de texto sin distinguir mayusculas. La usa la columna de email de la
-- parte 4 (auth), para que "Ana@x.com" y "ana@x.com" sean la misma cuenta con un UNIQUE comun.
CREATE EXTENSION IF NOT EXISTS citext;
