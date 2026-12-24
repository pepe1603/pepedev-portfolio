-- Nombre corto para el Hero ("José González"); el nombre completo sigue en full_name.
ALTER TABLE profile ADD COLUMN display_name VARCHAR(60);
UPDATE profile SET display_name = 'José González' WHERE id = 1;
