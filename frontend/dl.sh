#!/bin/bash
# Докачивание недостающих ассетов my.kzn.ru для реплики главной.
# Запуск: bash frontend/dl.sh
set -u
BASE="https://my.kzn.ru"
API="https://api-my.kzn.ru/storage"
DIR="$(cd "$(dirname "$0")" && pwd)/assets"

get() { # get <url> <dest>
  mkdir -p "$(dirname "$2")"
  if [ -s "$2" ]; then echo "skip $2"; return; fi
  curl -sfL --retry 2 -o "$2" "$1" && echo "ok   $2" || echo "FAIL $1"
}

# Шрифты Golos
for w in Regular Medium DemiBold Bold Black; do
  get "$BASE/storage/fonts/Golos/GolosText-$w.woff2" "$DIR/fonts/GolosText-$w.woff2"
done

# Логотип, метшин, карта (могли уже быть в reference)
get "$BASE/_nuxt/logo.4mn5hXaB.svg" "$DIR/logo.svg"
get "$BASE/_nuxt/metshin.CkrgM9Ip.png" "$DIR/metshin.png"
get "$BASE/_nuxt/map.Cq6WpyUG.png" "$DIR/map.png"

# Фон hero (видео)
get "$BASE/_nuxt/main2.DL7-gj0M.mp4" "$DIR/hero.mp4"

# Иллюстрации баннеров и timeline-карточек
get "$BASE/images/icons/il_2.png" "$DIR/banners/il_2.png"
get "$BASE/images/icons/il_4.png" "$DIR/banners/il_4.png"
get "$BASE/images/icons/il_3.png" "$DIR/banners/il_3.png"
get "$BASE/images/icons/timeline-card-img-1.png" "$DIR/timeline/card-1.png"
get "$BASE/images/icons/timeline-card-img-2.png" "$DIR/timeline/card-2.png"
get "$BASE/images/icons/timeline-card-img-3.png" "$DIR/timeline/card-3.png"

# Новости
get "$API/2026-12-03/XKEW73klQyorId6X.jpeg" "$DIR/news/1.jpeg"
get "$API/2026-12-03/H8kiUy6UL0CNao9d.jpeg" "$DIR/news/2.jpeg"
get "$API/2026-12-03/Xd4VYWjvpM4KMZ61.jpeg" "$DIR/news/3.jpeg"
get "$API/2026-12-03/RJWgwKtkTLISd1bq.jpeg" "$DIR/news/4.jpeg"
get "$API/2026-12-03/baz51M56NMSzJTbS.jpeg" "$DIR/news/5.jpeg"
get "$API/2026-12-03/v8jV9JRWHkjIZeSD.jpeg" "$DIR/news/6.jpeg"

# Мероприятия
get "$API/2026-11-27/IqKrZML3EC7x0Eyn.jpeg" "$DIR/events/1.jpeg"
get "$API/2026-11-27/wz7GXJCxeRhIvlI8.jpeg" "$DIR/events/2.jpeg"
get "$API/2026-11-27/ekei5w4BFaCOhdq2.jpeg" "$DIR/events/3.jpeg"
get "$API/2026-11-27/dFycgnZiEl1Rzjw2.jpeg" "$DIR/events/4.jpeg"
get "$API/2026-12-01/FmHnvPUYJuvEFQBU.jpeg" "$DIR/events/5.jpeg"

# Районы
get "$API/2025-04-29/RtWMhocEmJCU5Cz8.jpeg" "$DIR/districts/aviastroitelny.jpeg"
get "$API/2025-04-29/LBSd1eRYGeF63DRY.jpeg" "$DIR/districts/novo-savinovsky.jpeg"
get "$API/2024-12-05/BIgnzXAiKp7Zj6ZI.jpeg" "$DIR/districts/vahitovsky.jpeg"
get "$API/2024-12-05/3gIxJ9MNN9xsrZSM.jpeg" "$DIR/districts/privolzhsky.jpeg"
get "$API/2024-12-06/jrXdga7yFVCHAlFo.jpeg" "$DIR/districts/kirovsky.jpeg"
get "$API/2024-12-06/hbpazU67nAsqf4IU.jpeg" "$DIR/districts/moskovsky.jpeg"
get "$API/2024-08-29/bdm5HLZC4m3bMQEY.jpeg" "$DIR/districts/sovetsky.jpeg"

# Сервисы (иконки)
get "$API/2024-08-29/4CwYO8rdGVfN4Vww.png" "$DIR/services/gosuslugi.png"
get "$API/2024-08-29/Lx86PURNDnXWHdu7.png" "$DIR/services/priemnaya.png"
get "$API/2024-08-29/zsCuOlxL5C5VkZWw.png" "$DIR/services/shkolnik.png"
get "$API/2024-08-29/7NmgmhiDP4D91BgE.png" "$DIR/services/lokolo.png"
get "$API/2024-10-31/tvFnHEAoVYXe0Dol.jpeg" "$DIR/services/otkrytaya-kazan.jpeg"
get "$API/2024-08-29/z014l6Xf6oNrSxpX.png" "$DIR/services/parkingi.png"
get "$API/2024-08-29/OYZl9o8qcqhj6kCW.png" "$DIR/services/art-prospekt.png"
get "$API/2024-08-29/q56udIWDwzKXAqWC.png" "$DIR/services/shtrafy.png"
get "$API/2024-12-05/j6OtvadF7dolc9Is.jpeg" "$DIR/services/bot.jpeg"
get "$API/2024-12-05/MZ1slKBgPgBe8nKy.jpeg" "$DIR/services/moi-shtrafy.jpeg"

echo "done"
