target = "app/src/main/java/com/lera/avitov2/OverlayService.kt"
text = open(target, encoding="utf-8").read()

# 1. Лечим авторизацию Supabase для ключей sb_publishable_ (убираем ошибку HTTP 401)
text = text.replace(
    "'Authorization': 'Bearer ' + key,",
    "...(key.trim().startsWith('eyJ') ? {'Authorization': 'Bearer ' + key.trim()} : {}),"
)
text = text.replace("'apikey': key,", "'apikey': key.trim(),")

# 2. Добавляем умный автоперебор моделей Z.ai при перегрузке (429 / 1305)
old_ai_block = text[text.find("async function askAI()"):text.find("function calcLot(")]

new_ai_block = """async function askAI() {
  const fullChat = document.getElementById('chat-input').value.trim();
  const chatText = fullChat.slice(-1200);
  const zaiKey = (localStorage.getItem('zai_key') || '').trim();
  const primaryModel = (localStorage.getItem('zai_model') || 'glm-4.5-flash').trim();

  if (!zaiKey) {
    alert('Вставьте API ключ Z.ai во вкладке ⚙️');
    return;
  }

  // Список моделей для автоматического переключения при перегрузке сервера
  const modelsQueue = [primaryModel, 'glm-4.5-flash', 'glm-4.5-air', 'glm-4-flash', 'glm-4-air']
    .filter((v, i, a) => v && a.indexOf(v) === i);

  const stockSummary = dbBatches.map(b => {
    const items = dbStock.filter(s => s.batch_id === b.id && s.quantity > 0)
      .map(s => `${s.gender}: ${s.color_label} (${s.quantity} шт)`).join(', ');
    return `Партия: ${b.batch_name}. Цена: ${b.price_per_unit}₽. Вес: ${b.weight_range}. Замеры: ${b.measurements}. Примечание: ${b.notes || ''}. В наличии: ${items || 'закончились'}`;
  }).join('\\n\\n');

  const systemPrompt = `Ты — заботливая мама в декрете Лера, продаёшь новые многоразовые трусики для приучения к горшку на Авито из г. Стерлитамак.
Общайся тепло, вежливо, по делу, без воды. Используй актуальные данные склада:
${stockSummary || 'Размер L (бирка 110, маломерит): вес 11-18 кг, пояс 20-21 см (тянется до 54-56 см), бёдра 24-25 см, посадка 23.5 см, ножка 24-25 см (до 32-34 см). Цена 180 руб/шт.'}

Характеристики: ${dbSettings.material_info || 'Снаружи 100% хлопок Class A, внутри 6 слоёв впитывания и мембрана TPU. Удерживают 1 попис.'}
Доставка: ${dbSettings.delivery_info || 'Создаю персональное объявление на нужное количество штук.'}
Личный опыт: ${dbSettings.personal_experience || 'Дочке 11 мес (9 кг), сами носим — 1 попис держат отлично, луж нет.'}

ПРАВИЛА:
1. Никогда не упоминай сторонние маркетплейсы (Озон, ВБ) и мессенджеры (Ватсап, Телеграм).
2. Если клиент готов купить — посчитай сумму (180 * кол-во) и спроси: "Делать персональное объявление для оформления?"`;

  let lastError = '';
  for (let i = 0; i < modelsQueue.length; i++) {
    const currentModel = modelsQueue[i];
    document.getElementById('ai-output').value = i === 0
      ? `Думаю (${currentModel})... ⏳`
      : `Сервер занят, пробую запасную модель ${currentModel}... 🔄`;

    try {
      const response = await fetch('https://z.ai', {
        method: 'POST',
        headers: {
          'Authorization': 'Bearer ' + zaiKey,
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({
          model: currentModel,
          thinking: { type: 'disabled' },
          max_tokens: 400,
          messages: [
            { role: 'system', content: systemPrompt },
            { role: 'user', content: 'Текст с экрана чата Авито:\\n' + chatText }
          ]
        })
      });
      const data = await response.json();
      if (response.ok && data.choices?.[0]?.message?.content) {
        let reply = data.choices[0].message.content;
        reply = cleanStopWords(reply);
        document.getElementById('ai-output').value = reply;
        return; // Успешно получили ответ, выходим из цикла!
      }
      lastError = `(${response.status}) ${currentModel}: ${data.error?.message || JSON.stringify(data)}`;
    } catch (e) {
      lastError = `Сеть (${currentModel}): ${e.message}`;
    }
  }
  document.getElementById('ai-output').value = 'Все модели временно заняты. Последняя ошибка: ' + lastError;
}

"""

if old_ai_block:
    text = text.replace(old_ai_block, new_ai_block)
    open(target, "w", encoding="utf-8").write(text)
    print("Умный автовыбор моделей и фикс Supabase готовы!")
else:
    print("Не найден блок askAI, проверьте файл OverlayService.kt")
