# bess-optimizer: оптимальне керування накопичувачем за динамічних цін

Java 21, без зовнішніх залежностей.

## Збирання та запуск
```
javac -d out/classes $(find src/main -name "*.java")
javac -cp out/classes -d out/test src/test/java/ua/lpnu/bess/Tests.java
java -cp out/classes:out/test ua.lpnu.bess.Tests          # 18 перевірок
java -cp out/classes ua.lpnu.bess.app.Main demo           # 24 такти на імітованому пристрої
java -cp out/classes ua.lpnu.bess.app.Experiments         # експерименти -> out/results/*.csv
python3 plots.py                                          # графіки -> out/figs/*.png
```

## Структура
- `model` – параметри й модель накопичувача (ККД, межі, вартість зносу).
- `opt` – ДП-оптимізатор (рівняння Белмана), прогнозувальник, стратегії (без батареї, порогова, ДП, оракул).
- `sim` – часові ряди, синтетичний генератор, симулятор об'єкта.
- `device` – інтерфейс DeviceAdapter, імітований пристрій, адаптер EcoFlow, підпис HMAC-SHA256.
- `app` – цикл керування за планувальником (LiveRunner), експерименти.

## Важливо
- Синтетичні ціни/навантаження слугують лише для відтворюваних перевірок. Для реальних результатів завантажте дані Оператора ринку.
- `EcoFlowAdapter` не перевірено на живому пристрої: ключі показників і шаблони команд RIVER Pro задаються в `EcoFlowAdapter.Config`
  і мають бути підтверджені відповіддю API. Керування EcoFlow іде через хмару виробника.
- Ключі API передавайте через змінні середовища, не зберігайте в коді.

## Веб-панель
`java -cp out/web_classes:src/main/resources ua.lpnu.bess.app.WebServer 8080` (запуск з кореня проєкту, де є каталог data/), далі http://localhost:8080/.
Екрани: План доби, Параметри, Економічна оцінка, Пристрій (SimulatedDevice через LiveRunner). Лише JDK, без залежностей.
