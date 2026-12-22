# Wardrobe Module (`backend/app/modules/wardrobe`)

Модуль управления виртуальным гардеробом пользователя (`/api/v1/clothing-items`).

## Непроверенные внешние зависимости (ожидают слияния в `main`)
- `app.core.config.settings` (`storage_path`) - из ветки `backend-users-outfits`
- `app.core.database.get_session` - из ветки `backend-users-outfits`
- `app.modules.users.dependencies.uid`, `models.ident`, `service.fail` - из ветки `backend-users-outfits`
- `app.modules.outfits.models.items` (таблица `clothing_items` с `ondelete="RESTRICT"` в `outfit_items`) - из ветки `backend-users-outfits`
- `app.modules.image_processing.service.cut` - из ветки `image-processing`
