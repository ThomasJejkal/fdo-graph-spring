/**
 * Date and date-time parsing.
 *
 * Records contain dates in many shapes. `parseDate` recognises a fixed list of
 * unambiguous formats and normalises them to the ISO 8601 subset that the
 * pid-component `DateType` accepts. No guessing is done: a string either
 * matches one of the formats below or it is not a date.
 *
 * Supported:
 *  - ISO 8601: `2022-06-05`, `2022-06-05T19:48:04.5Z`, `2022-06-05 19:48:04+02:00`
 *  - compact: `20220605`, `20220605T194804Z`, `20220605 19:48:04 UTC`, `20220605194804`
 *  - slash, dotted and dashed numeric dates, day first: `05.06.2022`, `05/06/2022 19:48`
 *    (if the day-first reading is impossible but month-first works, e.g. `06/25/2022`, that one is used)
 *  - `2022/06/05`
 *  - English month names: `Sun, 05 Jun 2022 19:48:04 GMT`, `June 5th, 2022`
 *  - time zones: `Z`, `UTC`, `GMT`, `+02:00`, `+0200`, `UTC+02:00` and unambiguous abbreviations
 *    such as `CET` or `PST` (ambiguous ones like `IST` or `CST` are rejected)
 *  - Unix epoch seconds (10 digits) and milliseconds (13 digits)
 *
 * Values without a time zone are kept without one, so they are shown as local time.
 */
export interface ParsedDate {
    /** Normalised ISO 8601 string: `YYYY-MM-DD` or `YYYY-MM-DDTHH:MM:SS[.fff][Z|±HH:MM]`. */
    iso: string;
    hasTime: boolean;
    hasZone: boolean;
}

export interface ParseDateOptions {
    /**
     * Also accept forms that could be mistaken for other values: digit-only strings
     * (`20220605`, epoch timestamps). Use this when the type is known to hold a date.
     */
    lenient?: boolean;
}

const MONTH_NAMES = "(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|June?|July?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)";
const WEEKDAY = "(?:(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun)[a-z]*\\.?,?\\s+)?";
const MONTH_INDEX = ["jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"];

/** Offsets in minutes of zone abbreviations that have one meaning only. */
const ZONES: Record<string, number> = {
    Z: 0,
    UTC: 0,
    UT: 0,
    GMT: 0,
    WET: 0,
    WEST: 60,
    CET: 60,
    CEST: 120,
    EET: 120,
    EEST: 180,
    MSK: 180,
    EST: -300,
    EDT: -240,
    MST: -420,
    MDT: -360,
    PST: -480,
    PDT: -420,
    AKST: -540,
    AKDT: -480,
    HST: -600,
    JST: 540,
    KST: 540,
    AEST: 600,
    AEDT: 660,
    NZST: 720,
    NZDT: 780,
};

const ZONE = "(Z|[A-Za-z]{2,5}|(?:UTC|GMT)?[+-]\\d{2}(?::?\\d{2})?)";
const COLON_TIME = new RegExp(`^(\\d{1,2}):(\\d{2})(?::(\\d{2})(?:[.,](\\d+))?)?(?:\\s*${ZONE})?$`, "i");
const COMPACT_TIME = new RegExp(`^(\\d{2})(\\d{2})(\\d{2})?(?:[.,](\\d+))?(?:\\s*${ZONE})?$`, "i");

type Ymd = [number, number, number];

interface DateFormat {
    re: RegExp;
    /** Compact dates may be followed by a time without separator. */
    compact?: boolean;
    /** Returns candidate readings in order of preference. */
    read(m: RegExpExecArray): Ymd[];
}

const monthNumber = (name: string) => MONTH_INDEX.indexOf(name.slice(0, 3).toLowerCase()) + 1;

/** A capture group of a match that the pattern guarantees to take part in it. */
const group = (m: RegExpExecArray, index: number): string => m[index] ?? "";
const num = (m: RegExpExecArray, index: number): number => Number(group(m, index));

const DATE_FORMATS: DateFormat[] = [
    { re: /^(\d{4})-(\d{2})-(\d{2})/, read: (m) => [[num(m, 1), num(m, 2), num(m, 3)]] },
    { re: /^(\d{4})(\d{2})(\d{2})/, compact: true, read: (m) => [[num(m, 1), num(m, 2), num(m, 3)]] },
    { re: /^(\d{4})\/(\d{1,2})\/(\d{1,2})/, read: (m) => [[num(m, 1), num(m, 2), num(m, 3)]] },
    {
        re: /^(\d{1,2})([./-])(\d{1,2})\2(\d{4})/,
        read: (m) => [
            [num(m, 4), num(m, 3), num(m, 1)],
            [num(m, 4), num(m, 1), num(m, 3)],
        ],
    },
    {
        re: new RegExp(`^${WEEKDAY}(\\d{1,2})(?:st|nd|rd|th)?\\s+${MONTH_NAMES}\\.?,?\\s+(\\d{4})`, "i"),
        read: (m) => [[num(m, 3), monthNumber(group(m, 2)), num(m, 1)]],
    },
    {
        re: new RegExp(`^${WEEKDAY}${MONTH_NAMES}\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})`, "i"),
        read: (m) => [[num(m, 3), monthNumber(group(m, 1)), num(m, 2)]],
    },
];

const pad = (n: number, width = 2) => String(n).padStart(width, "0");

function daysInMonth(year: number, month: number): number {
    return new Date(Date.UTC(2000, month, 0)).getUTCDate() - (month === 2 && !isLeap(year) ? 1 : 0);
}

function isLeap(year: number): boolean {
    return (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
}

function validYmd([year, month, day]: Ymd): boolean {
    return year >= 1 && month >= 1 && month <= 12 && day >= 1 && day <= daysInMonth(year, month);
}

/** Returns `Z`, `+HH:MM` or `-HH:MM`, or undefined if the zone is unknown or ambiguous. */
function normalizeZone(zone: string): string | undefined {
    let minutes: number | undefined;
    const numeric = /^(?:UTC|GMT)?([+-])(\d{2})(?::?(\d{2}))?$/i.exec(zone);
    if (numeric) {
        const hours = Number(numeric[2]);
        const mins = Number(numeric[3] ?? 0);
        if (hours > 14 || mins > 59) return undefined;
        minutes = (numeric[1] === "-" ? -1 : 1) * (hours * 60 + mins);
    } else {
        minutes = ZONES[zone.toUpperCase()];
    }
    if (minutes === undefined) return undefined;
    if (minutes === 0) return "Z";
    const abs = Math.abs(minutes);
    return `${minutes < 0 ? "-" : "+"}${pad(Math.floor(abs / 60))}:${pad(abs % 60)}`;
}

function parseEpoch(value: string): ParsedDate | undefined {
    let ms: number;
    if (/^\d{13}$/.test(value)) ms = Number(value);
    else if (/^\d{10}(\.\d{1,9})?$/.test(value)) ms = Math.round(Number(value) * 1000);
    else return undefined;
    const date = new Date(ms);
    if (Number.isNaN(date.getTime())) return undefined;
    return { iso: date.toISOString(), hasTime: true, hasZone: true };
}

export function parseDate(input: string, options: ParseDateOptions = {}): ParsedDate | undefined {
    const value = input.trim();
    if (value.length < 8 || value.length > 64) return undefined;

    if (/^\d+$/.test(value)) {
        if (!options.lenient) return undefined;
        const epoch = parseEpoch(value);
        if (epoch) return epoch;
    } else if (/^\d{10}\.\d+$/.test(value)) {
        return options.lenient ? parseEpoch(value) : undefined;
    }

    for (const format of DATE_FORMATS) {
        const match = format.re.exec(value);
        if (!match) continue;
        const ymd = format.read(match).find(validYmd);
        if (!ymd) continue;
        const result = withTime(ymd, value.slice(match[0].length), format.compact === true);
        if (result) return result;
    }
    return undefined;
}

function withTime([year, month, day]: Ymd, rest: string, compact: boolean): ParsedDate | undefined {
    const date = `${pad(year, 4)}-${pad(month)}-${pad(day)}`;
    if (rest === "") return { iso: date, hasTime: false, hasZone: false };

    const separator = (compact ? /^(?:[Tt]|\s+)?/ : /^(?:[Tt]|,?\s+)/).exec(rest);
    if (!separator) return undefined;
    const time = rest.slice(separator[0].length);
    const match = COLON_TIME.exec(time) ?? (compact ? COMPACT_TIME.exec(time) : null);
    if (!match) return undefined;

    const hour = Number(match[1]);
    const minute = Number(match[2]);
    const second = Number(match[3] ?? 0);
    if (hour > 23 || minute > 59 || second > 59) return undefined;

    let zone: string | undefined;
    if (match[5] !== undefined) {
        zone = normalizeZone(match[5]);
        if (zone === undefined) return undefined;
    }

    const fraction = match[4] ? `.${match[4].slice(0, 9)}` : "";
    return {
        iso: `${date}T${pad(hour)}:${pad(minute)}:${pad(second)}${fraction}${zone ?? ""}`,
        hasTime: true,
        hasZone: zone !== undefined,
    };
}
