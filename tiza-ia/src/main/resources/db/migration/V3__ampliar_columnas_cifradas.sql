-- RF-14: el texto cifrado (AES-GCM en hexadecimal + prefijo; peor caso UTF-8: 3 bytes por carácter) ocupa más que el texto en claro.
ALTER TABLE conversacion ALTER COLUMN titulo SET DATA TYPE VARCHAR(1000);
ALTER TABLE mensaje ALTER COLUMN contenido SET DATA TYPE VARCHAR(200000);
