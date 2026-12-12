# Scan and Plan для Android

Установите dist/Scan-and-Plan.apk на Android 10 или новее. Приложение использует HTTPS API https://ubuntu.tailb1c6fc.ts.net через Tailscale Funnel на домашнем сервере. Ввод адреса сервера и Tailscale на телефоне не требуются. Зарегистрируйтесь с email и паролем длиной от 12 символов. Домашний сервер и Funnel должны быть включены.

В гардеробе добавьте фотографию из камеры или галереи, введите название и категорию. Для конструктора откройте «Мои образы», отметьте вещи, перетащите их на белом холсте и сохраните образ. Используемую вещь можно удалить после исключения из образов.

Android-клиент написан на Java и собирается без облачных сервисов. Для повторной сборки установите JDK и Android SDK Platform 35, Build Tools 35, задайте ANDROID_JAR и BUILD_TOOLS и выполните scripts/build-apk.sh. Локальный ключ обновлений хранится в .local/debug.jks.

Backend требует Python 3.12+ и uv. По умолчанию использует SQLite в backend/scanplan.db. Для PostgreSQL можно задать DATABASE_URL=postgresql+asyncpg://user:password@localhost/scanplan. Обработанные PNG сохраняются в backend/storage. При первом запуске обработчика нужны веса isnet-general-use в .local/models (rembg может скачать их). Сервер должен работать, пока используется приложение.
