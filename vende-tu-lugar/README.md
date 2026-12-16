# Vende tu lugar

Web para publicar el lugar de la calle que estás ocupando, cuando te vas. Quien quiere estacionar reserva, paga la espera y se encuentran para el cambio.

## Correr

```sh
npm install
npm run dev
```

La app queda en `http://127.0.0.1:4310`.

Los avisos viven en Postgres cuando hay `DATABASE_URL`. En desarrollo usa PGlite en `.pglite/`. En Cloudflare Workers usa D1.

El cobro de esta versión es de prueba: el monto queda retenido hasta que se confirma la entrega.

```sh
npm run build:vinext
npm run deploy:vinext
```
