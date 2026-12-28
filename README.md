# VibraLab — Laboratorio de Frecuencias, Sub-Bass y DSP

Aplicación web interactiva de procesamiento de audio en tiempo real (Web Audio API) pensada para canciones: subwoofer, super-woofer loud, surround, tremor, caja, 16 tambores, 12 platillos, 24 controles vocales, compresor y ecualizador de 32 bandas con arquitectura paralela para no bajar la voz.

Todo el procesamiento ocurre en el navegador (no requiere servidor ni claves API).

## Publicar en GitHub Pages

Este repositorio incluye el flujo automático en `.github/workflows/deploy.yml` y la configuración de rutas relativas en `vite.config.ts` (`base: './'`) para funcionar en cualquier subruta de GitHub Pages (por ejemplo, `https://<usuario>.github.io/<repositorio>/`).

1. **Hacer el repositorio público** (si usas el plan gratuito de GitHub): en GitHub ve a **Settings → General → Danger Zone → Change visibility → Public**.
2. **Activar GitHub Pages con Actions**: ve a **Settings → Pages → Build and deployment → Source** y selecciona **GitHub Actions**.
3. Al hacer push a la rama `main` (o ejecutar el flujo manualmente desde la pestaña **Actions**), la app se compilará y quedará publicada automáticamente.

## Ejecutar en local

```bash
npm install
npm run dev
```

## Compilar para producción

```bash
npm run build
npm run preview
```

Los archivos listos para hosting estático se generan en la carpeta `dist/`.
