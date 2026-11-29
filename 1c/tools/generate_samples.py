#!/usr/bin/env python3
"""
Генерирует синтетический набор клиентов MailForge и из одного источника делает:
  * samples/clients.csv, samples/clients.json          — корректные клиенты (группа «Корректные»)
  * samples/clients_bad.csv, samples/clients_bad.json  — «плохие» случаи, которые бывают в данных 1С
  * samples/clients_bad_manual.csv / .json             — ошибки формата, которых 1С не создаст (правка руками)
  * configuration/.../ТестовыеДанныеMailForge/Ext/Module.bsl — модуль 1С, который заводит тот же набор в базу
  * docs/test-cases.md                                 — какая строка какой случай проверяет

Файлы пишутся так же, как их пишет обработка 1С: UTF-8 без BOM, разделитель «;», перевод строки LF.
Запуск из папки 1c/:  python3 tools/generate_samples.py
"""
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
HEADER = ["email", "full_name", "consent", "consent_date", "segments"]
SEG_SEP = "|"

# ---------------------------------------------------------------- корректные клиенты
MALE = [("Александр", "aleksandr"), ("Дмитрий", "dmitriy"), ("Максим", "maksim"), ("Сергей", "sergey"),
        ("Андрей", "andrey"), ("Алексей", "aleksey"), ("Иван", "ivan"), ("Михаил", "mikhail"),
        ("Никита", "nikita"), ("Егор", "egor"), ("Артём", "artem")]
FEMALE = [("Анна", "anna"), ("Мария", "mariya"), ("Елена", "elena"), ("Ольга", "olga"),
          ("Наталья", "natalya"), ("Татьяна", "tatyana"), ("Ксения", "kseniya"), ("Дарья", "darya"),
          ("Юлия", "yuliya"), ("Ирина", "irina"), ("Алёна", "alena")]
SURNAMES = [("Иванов", "ivanov"), ("Смирнов", "smirnov"), ("Кузнецов", "kuznetsov"), ("Попов", "popov"),
            ("Васильев", "vasilev"), ("Соколов", "sokolov"), ("Морозов", "morozov"), ("Волков", "volkov"),
            ("Лебедев", "lebedev"), ("Новиков", "novikov"), ("Фёдоров", "fedorov")]
DOMAINS = ["example.com", "example.org", "example.net"]
SEGMENTS = ["VIP", "Москва", "Санкт-Петербург", "Новые", "Постоянные"]


def seg_for(i):
    """0..3 сегмента по простому правилу, чтобы были клиенты без сегмента и в нескольких сегментах."""
    k = i % 6
    if k == 0:
        return []
    if k == 1:
        return [SEGMENTS[i % 5]]
    if k == 2:
        return [SEGMENTS[i % 5], SEGMENTS[(i + 2) % 5]]
    if k == 3:
        return ["VIP", "Москва", "Постоянные"]
    return [SEGMENTS[(i + 1) % 5]]


good = []
for i in range(66):
    first, first_lat = (MALE if i % 2 == 0 else FEMALE)[(i // 2) % 11]
    last, last_lat = SURNAMES[(i * 7 + i // 11) % 11]
    if i % 2 == 1:  # женская фамилия
        last = last + "а"
        last_lat = last_lat + "a"
    email = f"{first_lat}.{last_lat}@{DOMAINS[i % 3]}"
    month = 1 + i % 10
    day = 1 + (i * 3) % 28
    good.append({
        "email": email,
        "full_name": f"{first} {last}",
        "consent": True,
        "consent_date": f"2026-{month:02d}-{day:02d}",
        "segments": seg_for(i),
    })

emails = [c["email"].lower() for c in good]
assert len(set(emails)) == len(emails), "дубли среди корректных клиентов"


def long_name(n):
    words = ["Константинопольская", "Христорождественская", "Александра-Мария", "Елизавета",
             "Владимировна", "фон", "Штрассенбург-Преображенская"]
    s = ""
    i = 0
    while len(s) < n:
        s += (" " if s else "") + words[i % len(words)]
        i += 1
    s = s[:n]
    if s.endswith(" ") or s.endswith("-"):
        s = s[:-1] + "а"
    assert len(s) == n
    return s


# ---------------------------------------------------------------- «плохие» случаи из данных 1С
# (запись, что проверяет, ожидаемый результат импорта)
first_good = good[0]["email"]
bad = [
    ({"email": "", "full_name": "Пётр Ёлкин", "consent": True, "consent_date": "2026-03-10", "segments": ["Новые"]},
     "Клиент без email", "Отклонить: email обязателен"),
    ({"email": "ivan.sokolovexample.com", "full_name": "Иван Соколов", "consent": True, "consent_date": "2026-04-01", "segments": []},
     "Нет символа @", "Отклонить: неверный формат email"),
    ({"email": "olga petrova@example.com", "full_name": "Ольга Петрова", "consent": True, "consent_date": "2026-04-02", "segments": []},
     "Пробел внутри адреса", "Отклонить: неверный формат email"),
    ({"email": " pavel.orlov@example.com ", "full_name": "Павел Орлов", "consent": True, "consent_date": "2026-04-03", "segments": ["Москва"]},
     "Пробелы в начале и в конце адреса", "Принять, пробелы обрезаются"),
    ({"email": "nina@@example.com", "full_name": "Нина Зайцева", "consent": True, "consent_date": "2026-04-04", "segments": []},
     "Два символа @", "Отклонить: неверный формат email"),
    ({"email": "kirill.belov@", "full_name": "Кирилл Белов", "consent": True, "consent_date": "2026-04-05", "segments": []},
     "Нет домена после @", "Отклонить: неверный формат email"),
    ({"email": "duplicate.same@example.com", "full_name": "Роман Гусев", "consent": True, "consent_date": "2026-05-01", "segments": ["VIP"]},
     "Дубль email внутри файла, первая запись", "Принять"),
    ({"email": "duplicate.same@example.com", "full_name": "Роман Гусев (повтор)", "consent": True, "consent_date": "2026-05-02", "segments": ["Новые"]},
     "Дубль email внутри файла, вторая запись (точное совпадение)", "Отклонить: email уже есть в запросе"),
    ({"email": "Case.Test@Example.com", "full_name": "Вера Комарова", "consent": True, "consent_date": "2026-05-03", "segments": []},
     "Дубль с другим регистром, первая запись", "Принять"),
    ({"email": "case.test@example.com", "full_name": "Вера Комарова", "consent": True, "consent_date": "2026-05-04", "segments": []},
     "Дубль с другим регистром, вторая запись", "Отклонить: email уже есть (без учёта регистра)"),
    ({"email": first_good.replace("aleksandr.ivanov", "Aleksandr.Ivanov").replace("example.com", "EXAMPLE.com"),
      "full_name": "Александр Иванов", "consent": True, "consent_date": "2026-05-05", "segments": []},
     f"Совпадает с {first_good} из clients.csv, другой регистр", "Отклонить, если clients.csv уже загружен"),
    ({"email": "no.consent@example.com", "full_name": "Григорий Никитин", "consent": False, "consent_date": None, "segments": ["Москва"]},
     "Нет согласия на рассылку", "Принять, но не ставить в очередь рассылки"),
    ({"email": "consent.false.date@example.com", "full_name": "Лидия Медведева", "consent": False, "consent_date": "2026-02-14", "segments": []},
     "Согласия нет, но дата согласия заполнена", "Принять, дата согласия не сохраняется"),
    ({"email": "long.name@example.com", "full_name": long_name(250), "consent": True, "consent_date": "2026-06-01", "segments": []},
     "Имя 250 символов (в БД full_name до 200)", "Отклонить: имя длиннее 200 символов"),
    ({"email": "name200@example.com", "full_name": long_name(200), "consent": True, "consent_date": "2026-06-02", "segments": []},
     "Имя ровно 200 символов (граница)", "Принять"),
    ({"email": "quotes.semicolon@example.com", "full_name": 'Анна "Аня" Кузнецова; отдел продаж', "consent": True, "consent_date": "2026-06-03", "segments": ["VIP"]},
     "Кавычки и «;» в имени (экранирование CSV)", "Принять, имя без искажений"),
    ({"email": "many.segments@example.com", "full_name": "Степан Широков", "consent": True, "consent_date": "2026-06-04", "segments": ["VIP", "Москва", "Новые", "Постоянные"]},
     "Клиент в четырёх сегментах", "Принять, привязать ко всем сегментам"),
    ({"email": "yo.cyrillic@example.com", "full_name": "Фёкла Ёжикова-Щукина", "consent": True, "consent_date": "2026-06-05", "segments": ["Санкт-Петербург"]},
     "Кириллица с ё, щ и дефисом в имени", "Принять, имя без искажений"),
]

# ---------------------------------------------------------------- ошибки формата (в 1С такие данные не появятся)
# Код отказа в ответе API для каждой строки bad (None = строка принимается).
BAD_CODES = [
    ("EMAIL_REQUIRED", "Не указан email"),
    ("EMAIL_INVALID", "Неверный формат email"),
    ("EMAIL_INVALID", "Неверный формат email"),
    None,
    ("EMAIL_INVALID", "Неверный формат email"),
    ("EMAIL_INVALID", "Неверный формат email"),
    None,
    ("EMAIL_DUPLICATE_IN_REQUEST", "Email уже встречается выше в этом запросе"),
    None,
    ("EMAIL_DUPLICATE_IN_REQUEST", "Email уже встречается выше в этом запросе"),
    ("EMAIL_ALREADY_EXISTS", "Клиент с таким email уже есть"),
    None,
    None,
    ("NAME_TOO_LONG", "Имя длиннее 200 символов"),
    None,
    None,
    None,
    None,
]
assert len(BAD_CODES) == len(bad)

manual_csv = [
    ("manual.consent.empty@example.com;Олег Ершов;;2026-07-01;", "Пустое поле consent", "Отклонить: consent обязателен"),
    ("manual.consent.da@example.com;Олег Ершов;да;2026-07-01;", "consent = «да» вместо true", "Отклонить: допустимо только true/false"),
    ("manual.date.ru@example.com;Олег Ершов;true;15.09.2026;", "Дата в формате ДД.ММ.ГГГГ", "Отклонить: дата только ГГГГ-ММ-ДД"),
    ("manual.columns@example.com;Олег Ершов;true", "Не хватает колонок", "Отклонить строку: неверное число полей"),
    ("manual.segments.semicolon@example.com;Олег Ершов;true;2026-07-01;VIP;Москва", "Сегменты через «;» без кавычек", "Отклонить строку: лишняя колонка"),
]
manual_json = [
    ({"email": "manual.consent.string@example.com", "full_name": "Олег Ершов", "consent": "true", "consent_date": "2026-07-01", "segments": []},
     "consent строкой \"true\"", "Отклонить: consent должен быть boolean"),
    ({"full_name": "Олег Ершов", "consent": True, "consent_date": "2026-07-01", "segments": []},
     "Нет ключа email", "Отклонить: email обязателен"),
    ({"email": "manual.segments.string@example.com", "full_name": "Олег Ершов", "consent": True, "consent_date": "2026-07-01", "segments": "VIP|Москва"},
     "segments строкой, а не массивом", "Отклонить: segments должен быть массивом"),
    ({"email": "manual.date.ru@example.com", "full_name": "Олег Ершов", "consent": True, "consent_date": "15.09.2026", "segments": []},
     "Дата в формате ДД.ММ.ГГГГ", "Отклонить: дата только ГГГГ-ММ-ДД"),
]


# ---------------------------------------------------------------- запись файлов (как в 1С)
def csv_field(v):
    if any(ch in v for ch in (";", '"', "\n", "\r")):
        return '"' + v.replace('"', '""') + '"'
    return v


def csv_row(c):
    return ";".join([
        csv_field(c["email"]),
        csv_field(c["full_name"]),
        "true" if c["consent"] else "false",
        c["consent_date"] or "",
        csv_field(SEG_SEP.join(c["segments"])),
    ])


def json_obj(c):
    return {
        "email": c["email"] or None,
        "full_name": c["full_name"] or None,
        "consent": c["consent"],
        "consent_date": c["consent_date"] or None,
        "segments": list(c["segments"]),
    }


def write(rel, text):
    path = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


def write_csv(rel, rows):
    write(rel, "\n".join([";".join(HEADER)] + rows) + "\n")


def write_json(rel, objs):
    write(rel, json.dumps(objs, ensure_ascii=False, indent=2) + "\n")


bad_records = [b[0] for b in bad]
write_csv("samples/clients.csv", [csv_row(c) for c in good])
write_json("samples/clients.json", [json_obj(c) for c in good])
write_csv("samples/clients_bad.csv", [csv_row(c) for c in bad_records])
write_json("samples/clients_bad.json", [json_obj(c) for c in bad_records])
write_csv("samples/clients_bad_manual.csv", [r[0] for r in manual_csv])
write_json("samples/clients_bad_manual.json", [r[0] for r in manual_json])

# Пример запроса к API и ожидаемого ответа (на проблемных клиентах, при уже загруженном clients.json).
write_json("samples/api-import-request.json", {
    "source": "1C",
    "requestId": "3f0c9a52-7d1e-4b8a-9c3e-1a2b3c4d5e6f",
    "clients": [json_obj(c) for c in bad_records],
})
errors = [{"index": i, "email": bad_records[i - 1]["email"] or None, "code": code[0], "message": code[1]}
          for i, code in enumerate(BAD_CODES, start=1) if code]
write_json("samples/api-import-response.json", {
    "importBatchId": 2,
    "requestId": "3f0c9a52-7d1e-4b8a-9c3e-1a2b3c4d5e6f",
    "dryRun": False,
    "totalRows": len(bad_records),
    "acceptedRows": len(bad_records) - len(errors),
    "rejectedRows": len(errors),
    "errors": errors,
})


# ---------------------------------------------------------------- модуль 1С
def bsl_str(s):
    return '"' + (s or "").replace('"', '""') + '"'


def bsl_date(d):
    return "'" + (d.replace("-", "") if d else "00010101") + "'"


def bsl_call(c):
    return (f"\tДобавитьКлиента(Группа, {bsl_str(c['email'])}, {bsl_str(c['full_name'])}, "
            f"{'Истина' if c['consent'] else 'Ложь'}, {bsl_date(c['consent_date'])}, "
            f"{bsl_str(SEG_SEP.join(c['segments']))}, Сегменты);")


bsl = []
bsl.append("Функция ЗаполнитьТестовыхКлиентов() Экспорт")
bsl.append("")
bsl.append('\tЕсли Не Справочники.Клиенты.НайтиПоНаименованию("Корректные", Истина).Пустая() Тогда')
bsl.append('\t\tВозврат "Тестовые клиенты уже есть в базе, повторно не заполняю.";')
bsl.append("\tКонецЕсли;")
bsl.append("")
bsl.append("\tНачатьТранзакцию();")
bsl.append("\tПопытка")
bsl.append("\t\tСегменты = Новый Соответствие;")
bsl.append("")
bsl.append('\t\tГруппа = СоздатьГруппу("Корректные");')
for c in good:
    bsl.append("\t" + bsl_call(c))
bsl.append("")
bsl.append('\t\tГруппа = СоздатьГруппу("Проблемные случаи");')
for c in bad_records:
    bsl.append("\t" + bsl_call(c))
bsl.append("")
bsl.append("\t\tЗафиксироватьТранзакцию();")
bsl.append("\tИсключение")
bsl.append("\t\tОтменитьТранзакцию();")
bsl.append("\t\tВызватьИсключение;")
bsl.append("\tКонецПопытки;")
bsl.append("")
bsl.append(f'\tВозврат "Добавлено клиентов: {len(good) + len(bad_records)} (корректных {len(good)}, проблемных {len(bad_records)}).";')
bsl.append("")
bsl.append("КонецФункции")
bsl.append("""
Функция СоздатьГруппу(Наименование)

	Группа = Справочники.Клиенты.СоздатьГруппу();
	Группа.Наименование = Наименование;
	Группа.Записать();
	Возврат Группа.Ссылка;

КонецФункции

Процедура ДобавитьКлиента(Группа, ЭлектроннаяПочта, ПолноеИмя, Согласие, ДатаСогласия, СписокСегментов, Сегменты)

	Клиент = Справочники.Клиенты.СоздатьЭлемент();
	Клиент.Родитель = Группа;
	Клиент.ЭлектроннаяПочта = ЭлектроннаяПочта;
	Клиент.ПолноеИмя = ПолноеИмя;
	Клиент.Наименование = Лев(ПолноеИмя, 150);
	Клиент.СогласиеНаРассылку = Согласие;
	Клиент.ДатаСогласия = ДатаСогласия;

	Для Каждого ИмяСегмента Из СтрРазделить(СписокСегментов, "|", Ложь) Цикл
		СтрокаСегмента = Клиент.Сегменты.Добавить();
		СтрокаСегмента.Сегмент = ПолучитьСегмент(ИмяСегмента, Сегменты);
	КонецЦикла;

	Клиент.Записать();

КонецПроцедуры

Функция ПолучитьСегмент(ИмяСегмента, Сегменты)

	Сегмент = Сегменты.Получить(ИмяСегмента);
	Если Сегмент = Неопределено Тогда
		Сегмент = Справочники.СегментыКлиентов.НайтиПоНаименованию(ИмяСегмента, Истина);
		Если Сегмент.Пустая() Тогда
			НовыйСегмент = Справочники.СегментыКлиентов.СоздатьЭлемент();
			НовыйСегмент.Наименование = ИмяСегмента;
			НовыйСегмент.Записать();
			Сегмент = НовыйСегмент.Ссылка;
		КонецЕсли;
		Сегменты.Вставить(ИмяСегмента, Сегмент);
	КонецЕсли;
	Возврат Сегмент;

КонецФункции
""")
bsl_path = os.path.join(ROOT, "configuration/CommonModules/ТестовыеДанныеMailForge/Ext/Module.bsl")
os.makedirs(os.path.dirname(bsl_path), exist_ok=True)
with open(bsl_path, "w", encoding="utf-8-sig", newline="\r\n") as f:
    f.write("\n".join(bsl))


# ---------------------------------------------------------------- таблица случаев
def md(s):
    return (s or "").replace("|", "\\|")


def short(s, n=40):
    s = s or ""
    return s if len(s) <= n else s[:n] + f"… ({len(s)} симв.)"


lines = []
lines.append("# Тестовые случаи импорта клиентов\n")
lines.append(f"В 1С заводится {len(good) + len(bad_records)} клиентов: {len(good)} корректных (группа «Корректные») "
             f"и {len(bad_records)} проблемных (группа «Проблемные случаи»). Файлы с ошибками формата "
             "(`clients_bad_manual.*`) в 1С не появятся: 1С не может записать пустое булево или дату не в том формате, "
             "поэтому их сделали руками.\n")
lines.append("Номер строки считается в CSV-файле, первая строка — заголовок. В JSON и в запросе к API тот же порядок: строка N в CSV = элемент N−1 массива `clients` (`index` в ответе API, с единицы).\n")
lines.append("## clients.csv / clients.json\n")
lines.append(f"Строки 2–{len(good) + 1}: {len(good)} корректных клиентов, все с согласием, у части 0 сегментов, у части 2–3 сегмента. "
             "Ожидается: все приняты.\n")
lines.append("## clients_bad.csv / clients_bad.json\n")
lines.append("| Строка | email | Имя | Что проверяет | Ожидаемый результат | Код в ответе API |")
lines.append("| --- | --- | --- | --- | --- | --- |")
for n, ((c, what, exp), code) in enumerate(zip(bad, BAD_CODES), start=2):
    em = f"`{c['email']}`" if c["email"] else "(пусто)"
    lines.append(f"| {n} | {md(em)} | {md(short(c['full_name']))} | {md(what)} | {md(exp)} | {('`' + code[0] + '`') if code else '—'} |")
lines.append("\n## clients_bad_manual.csv\n")
lines.append("| Строка | Что проверяет | Ожидаемый результат |")
lines.append("| --- | --- | --- |")
for n, (_, what, exp) in enumerate(manual_csv, start=2):
    lines.append(f"| {n} | {md(what)} | {md(exp)} |")
lines.append("\n## clients_bad_manual.json\n")
lines.append("| Элемент | Что проверяет | Ожидаемый результат |")
lines.append("| --- | --- | --- |")
for n, (_, what, exp) in enumerate(manual_json, start=1):
    lines.append(f"| {n} | {md(what)} | {md(exp)} |")
lines.append("")
write("docs/test-cases.md", "\n".join(lines))

print(f"good={len(good)} bad={len(bad_records)} manual_csv={len(manual_csv)} manual_json={len(manual_json)}")
