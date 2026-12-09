-- Generación progresiva: una respuesta que se detuvo (por la persona o por un fallo) se conserva parcial y queda marcada.
ALTER TABLE mensaje ADD COLUMN interrumpida BOOLEAN DEFAULT FALSE NOT NULL;
