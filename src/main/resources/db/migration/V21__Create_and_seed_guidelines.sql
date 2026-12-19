CREATE TABLE guidelines (
    id UUID PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    deleted_at TIMESTAMP,
    markdown_bg TEXT NOT NULL,
    markdown_en TEXT NOT NULL,
    CONSTRAINT chk_guidelines_singleton CHECK (id = '00000000-0000-0000-0000-000000000001'),
    CONSTRAINT chk_guidelines_markdown_bg CHECK (LENGTH(BTRIM(markdown_bg)) BETWEEN 1 AND 100000),
    CONSTRAINT chk_guidelines_markdown_en CHECK (LENGTH(BTRIM(markdown_en)) BETWEEN 1 AND 100000)
);

-- Preserve the published Bulgarian and English rules at https://demonlist.gdbgc.com/rules.
INSERT INTO guidelines (id, created_at, updated_at, markdown_bg, markdown_en)
VALUES ('00000000-0000-0000-0000-000000000001', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
$bg$# Правила и насоки на BGDL

Тази секция описва правилата, по които BGDL обработва рекорди и позициониране на нива в Demon List-а. Насоките могат да се променят с времето и всички промени влизат в сила веднага след публикуването им. Ако имаш въпроси или нещо не ти е ясно, можеш да се свържеш с екипа на BGDL за уточнение.

## Подаване на рекорди

### Видео доказателство:

- Задължително е да се предостави видео доказателство за completion-а.
- Има редки изключения (главно за много стари completion-и), но само ако играчът е достатъчно trusted.
- Видеото трябва да съдържа click-ове ИЛИ да се предостави raw footage с click-ове.

### Хакове и модификации:

- Позволените хакове са 1:1 със списъка на Pointercrate.
- Ако не сте сигурни дали нещо е позволено, питайте list admin предварително.

### Официално копие на нивото:

- Нивото трябва да се играе на официално копие от сървърите на Geometry Dash.
- Не се приемат рекорди от лични копия (created tab).

## Позициониране на нива

### Extreme Demon нива:

Всяко ниво, което е:

- Rated Extreme Demon
- Минато легитимно
- От български играч

### Неприемливи нива:

- Challenge-и не се добавят.
- Shitty нива няма да се добавят, независимо от всичко.

### Нерейтнати нива:

Възможно е добавяне на нива, които не са rated, но:

- Процесът е по-субективен
- В повечето случаи ще има гласуване или обсъждане от админите

## Допълнителни уточнения

### 2-Player (2p) нива:

- Ако минете 2p solo, е задължителен handcam, за да бъде приет рекордът.

### LDM / ULDM:

- LDM-и от самото ниво са позволени.
- External LDM (ULDM):
  - Задължително питайте list admin дали е позволен.
  - Ако премахва твърде много обекти — рекордът няма да бъде приет.
$bg$,
$en$# BGDL Rules & Guidelines

This section describes the rules BGDL follows for verifying record submissions and placing levels on the Demon List. Guidelines may evolve over time and any updates take effect immediately upon publication. If you have questions or need clarification, feel free to contact the BGDL staff team.

## Record Submissions

### Video Proof:

- Full video proof of the completion is mandatory.
- Rare exceptions exist (primarily for very old completions), only if the player is sufficiently trusted.
- The video must include audible clicks OR be accompanied by raw footage containing clicks.

### Hacks & Modifications:

- Allowed hacks match the official Pointercrate guidelines 1:1.
- If you are unsure whether a mod or setting is allowed, ask a list admin beforehand.

### Official Level Copy:

- The level must be played on the official copy hosted on Geometry Dash servers.
- Completions achieved on personal copies (created tab) are not accepted.

## Level Placement

### Extreme Demon Levels:

Any level that is:

- A rated Extreme Demon
- Legitimately beaten
- Completed by a Bulgarian player

### Unacceptable Levels:

- Challenges are not added to the list.
- Shitty levels will never be added, regardless of difficulty.

### Unrated Levels:

Adding unrated levels is possible, however:

- The evaluation process is more subjective
- In most cases it requires an admin vote or discussion

## Additional Clarifications

### 2-Player (2p) Levels:

- When completing a 2p level solo, a handcam is mandatory for the record to be accepted.

### LDM / ULDM:

- Built-in LDM modes inside the level are always allowed.
- External LDM (ULDM):
  - Always ask a list admin beforehand whether the copy is approved.
  - If it removes too many visual objects, the record will be rejected.
$en$);
