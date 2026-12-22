# Hostile inputs

These are the values to pick from when you build the attack list. Every Kotlin fact marked ✔ was checked on the project's JVM toolchain. Use them as test inputs, not as trivia.

## Integers

| Value | Why |
|---|---|
| `-1`, `0`, `1` | Always. Sign errors, empty-vs-one, and `>` vs `>=`. |
| `L - 1`, `L`, `L + 1` for every limit `L` | Off-by-one at every documented or implied limit (max calories, max name length, page size). |
| `Int.MIN_VALUE`, `Int.MAX_VALUE` | `abs(Int.MIN_VALUE)` is still negative, and `MAX_VALUE + 1` wraps. |
| A sum that crosses `Int.MAX_VALUE` | ✔ `listOf(Int.MAX_VALUE, 1).sum() == Int.MIN_VALUE`. `sumOf { it.calories }` on a list of big values goes negative without any error. |
| `"2147483648"`, `"99999999999999999999"` | They overflow `Int` and `Long`, so `toIntOrNull()` returns `null`. Is that reported as "not a number" or as "too large"? |

## Floating point

| Value | Why |
|---|---|
| `0.1 + 0.2` | ✔ `!= 0.3`. Equality on computed doubles is a bug: compare with `plusOrMinus`. |
| `Double.NaN` | ✔ `NaN == NaN` is `false`. Every comparison is false, so range checks pass silently. |
| `Double.POSITIVE_INFINITY`, `NEGATIVE_INFINITY` | `"Infinity".toDouble()` parses. |
| `-0.0` | ✔ `-0.0 == 0.0` but `(-0.0).equals(0.0)` is `false`, so it behaves differently in `data class` equality and sets. Shown as `"-0.0"`. |
| Rounding at `.5` | `0.5`, `1.5`, `2.5`: which rounding mode does the formatter use? |

## Strings: blank and invisible

| Value | Why |
|---|---|
| `""` | Always. |
| `" "` | Always. Is it "empty" or a valid name? |
| `"\t\n"` | Whitespace other than a plain space. |
| `" "` (NBSP) | ✔ Kotlin `trim()` and `isBlank()` treat it as whitespace. ✔ Java's `String.trim()` and `String.strip()` don't, so code that mixes them disagrees. |
| `"​"` (zero-width space) | ✔ `trim()` does **not** remove it and `isBlank()` is `false`. An invisible name passes a "not blank" check. |
| `"  Pizza  "` | Leading and trailing whitespace: is it trimmed before the length check and before saving? |

## Strings: length and Unicode

`String.length` counts UTF-16 code units, not the characters a user sees.

| Value | `.length` ✔ | What the user sees |
|---|---|---|
| `"👍"` | 2 | 1 |
| `"👍🏽"` (skin tone) | 4 | 1 |
| `"👨‍👩‍👧‍👦"` (ZWJ family) | 11 | 1 |
| `"🇳🇱"` (flag) | 4 | 1 |
| `"é"` (precomposed U+00E9) | 1 | 1 |
| `"é"` (e + combining accent) | 2 | 1, and `!= "é"` without normalization |

For every length limit `L`, test: `L` ASCII characters, `L` emoji, `L + 1` emoji, and a string that only goes over `L` because of a multi-unit emoji. Decide (or ask) whether the limit is in graphemes, code points or code units. The test pins that decision down. Graphemes on the JVM: `java.text.BreakIterator.getCharacterInstance()`.

## Strings: look like numbers

| Value | Why |
|---|---|
| `"١٢٣"` (Arabic-Indic digits) | ✔ `"١٢٣".toIntOrNull() == 123`: Kotlin accepts any Unicode digit. |
| `"+5"` | ✔ `toIntOrNull() == 5`. Is a plus sign allowed? |
| `"1,5"` vs `"1.5"` | Dutch users type a decimal comma. Which one is accepted, and is it locale-dependent? |
| `"1_000"`, `"1 000"`, `"1.000"` | Thousands separators (`"1.000"` is one thousand in Dutch). |
| `"0x10"`, `"1e3"`, `"007"` | Hex, scientific notation, leading zeros. |
| `"250 kcal"`, `"12👍🏽"` | Trailing junk. |
| `"-"`, `"--1"`, `"-0"` | Sign only, double sign, negative zero. |

## Strings: other

| Value | Why |
|---|---|
| `"%s"`, `"%d"`, `"{0}"` | Format-string injection into `String.format` or resources. |
| `"'"`, `"\""`, `"\\"` | Quoting, escaping, and building JSON or SQL by hand. |
| `"שלום"`, `"مرحبا"` | Right-to-left text: ordering, truncation with ellipsis. |
| `"I"` lowercased with `Locale("tr")` | ✔ becomes `"ı"`. Case-insensitive comparison without `Locale.ROOT` breaks. |
| `"a".repeat(10_000)` | Very long input: truncation, performance, no crash. |

## Collections

| Value | Why |
|---|---|
| `emptyList()` | Division by zero in averages, `first()` throwing, the empty-state UI. |
| One element | Fencepost errors in joins, separators and pagination. |
| Many, including duplicates | Grouping, `distinct`, and `associateBy` silently dropping duplicates. |
| Unsorted input | Does the code sort, or assume input is already sorted? |
| Items with `deletedAt != null` | Soft-deleted rows must never appear in a user-facing result or total. |
| The same id twice | Updates and deletes by id when ids collide. |

## Days and time

Always inject time: `Clock.fixed(instant, zone)` or a `() -> Instant` lambda.

| Value | Why |
|---|---|
| `23:59:59.999` and `00:00:00.000` local | Which day does a meal logged at midnight belong to? |
| Europe/Amsterdam DST, last Sunday of March 02:00 → 03:00 | A local time that doesn't exist. Does a day have 23 hours? |
| Europe/Amsterdam DST, last Sunday of October 03:00 → 02:00 | A local time that happens twice. Does a day have 25 hours? |
| A meal logged in `Europe/Amsterdam`, read with zone `America/New_York` | The stored epoch day must not move when the device zone changes. |
| `LocalDate.ofEpochDay(0)`, `ofEpochDay(-1)` | Epoch day `0` used as "unset", and dates before 1970. |
| `createdAt == updatedAt`, `updatedAt < createdAt` | Clock skew and conflict ordering for the future sync. |

## Ordering and collaborators

| Scenario | Why |
|---|---|
| The same event twice in a row | Double tap: two inserts, or two deletes of one id. |
| An event before the first emission | The user acts while the state is still `Loading`. |
| Update or delete of an unknown or soft-deleted id | No-op, error, or resurrecting a deleted row? |
| The collaborator throws on the first call, then succeeds | Is there retry, and is the state recovered or stuck in error? |
| The collaborator emits, then throws | Is the last good state kept, or replaced by an error? |
| The collaborator never emits | The test must still finish: assert the state with `expectNoEvents()`. |
| The collaborator emits the same value twice | `StateFlow` conflates it. Does the code rely on seeing both? |
| Cancellation mid-operation | Leaving the screen while a save is running: half-written state? |
