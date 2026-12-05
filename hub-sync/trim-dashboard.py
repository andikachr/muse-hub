#!/usr/bin/env python3
"""Trim a Bank Konten getDashboard result into the compact hub payload.

Usage: trim-dashboard.py <raw-dashboard.json> <out-staging.json>

The raw input is the pantau-youtube `getdashboard` action result —
either the bare dashboard object or the tool wrapper {"data": {...}}.
The output carries only what the Muse Hub panels render: counts,
awaiting-verdict cards, and per-channel pipeline rows. Video notes
(long internal production logs) are deliberately NOT exported.
"""
import json
import sys
from datetime import datetime, timezone, timedelta

JST = timezone(timedelta(hours=9))


def slot_parts(iso):
    """planned_at (ISO, UTC) -> (kind, 'HH.MM', day, month) in JST."""
    if not iso:
        return None
    try:
        dt = datetime.fromisoformat(iso.replace("Z", "+00:00")).astimezone(JST)
    except ValueError:
        return None
    today = datetime.now(JST).date()
    delta = (dt.date() - today).days
    kind = "today" if delta == 0 else "tomorrow" if delta == 1 else "date"
    return kind, dt.strftime("%H.%M"), dt.day, dt.month


def slot_label(iso, lang):
    p = slot_parts(iso)
    if p is None:
        return None
    kind, time, day, month = p
    if kind == "today":
        return time
    if kind == "tomorrow":
        return ("besok " if lang == "id" else "tomorrow ") + time
    return f"{day}/{month} {time}"


def pill_for(v):
    if v.get("on_hold"):
        return "tahan", "Ditahan", "Held"
    if v["status"] == "awaiting_verdict":
        return "jadwal", "Menunggu ACC", "Awaiting approval"
    if v.get("scheduled"):
        return "jadwal", "Terjadwal", "Scheduled"
    if v["status"] == "in_production":
        return "produksi", "Diproduksi", "In production"
    if v["status"] == "script":
        return "produksi", "Naskah", "Script"
    if v["status"] == "queued":
        return "siap", "Antre", "Queued"
    return "siap", "Siap", "Ready"


def stok_board(channels, awaiting, counts):
    """The Stok Konten board in the generic v1.7 board shape.

    Same content the v1.6.4 panel rendered from the legacy fields —
    summary chips, awaiting cards (held videos become locked items),
    and one 'chips' group per channel — expressed as board data so
    the generic renderer draws it. See docs/FORMAT-PAPAN.md.
    """
    awaiting_items = []
    for v in awaiting:
        arc = ""
        if v.get("arc_name"):
            arc = v["arc_name"] + (f" · Part {v['arc_part']}" if v.get("arc_part") else "") + " · "
        lbl_id = slot_label(v.get("planned_at"), "id")
        lbl_en = slot_label(v.get("planned_at"), "en")
        detail_id = arc + (f"slot {lbl_id}" if lbl_id else "slot belum diatur")
        detail_en = arc + (f"slot {lbl_en}" if lbl_en else "no slot set yet")
        tags = [
            {"text": v.get("channel_name") or "", "tone": ""},
            {"text": "SHORTS" if v.get("format") == "shorts" else "VIDEO PANJANG",
             "text_en": "SHORTS" if v.get("format") == "shorts" else "LONG VIDEO", "tone": ""},
        ]
        if v.get("on_hold"):
            tags.append({"text": "DITAHAN — STOK BUSUR", "text_en": "HELD — ARC STOCK", "tone": "red"})
        awaiting_items.append({
            "id": f"v{v['id']}",
            "title": v["title"],
            "detail_id": detail_id,
            "detail_en": detail_en,
            "tags": tags,
            "chips": [],
            "status_key": "on_hold" if v.get("on_hold") else "awaiting",
            "awaiting": True,
            "locked": bool(v.get("on_hold")),
            "lock_note_id": "Jangan tayang duluan." if v.get("on_hold") else None,
            "lock_note_en": "Do not air this ahead of its turn." if v.get("on_hold") else None,
            "video_id": v["id"],
            "planned_at": v.get("planned_at"),
        })
    groups = []
    for ch in channels:
        times = []
        items = []
        for v in ch["pipeline"]:
            p = slot_parts(v.get("planned_at"))
            if p and p[1] not in times:
                times.append(p[1])
            chips = []
            lbl_id = slot_label(v.get("planned_at"), "id")
            if lbl_id:
                chips.append({"label_id": lbl_id, "label_en": slot_label(v.get("planned_at"), "en"), "tone": "slot"})
            tone, pill_id, pill_en = pill_for(v)
            chips.append({"label_id": pill_id, "label_en": pill_en, "tone": tone})
            items.append({
                "id": f"v{v['id']}",
                "title": v["title"],
                "detail_id": "",
                "detail_en": "",
                "tags": [],
                "chips": chips,
                "status_key": v["status"],
                "awaiting": False,
                "locked": False,
                "lock_note_id": None,
                "lock_note_en": None,
                "video_id": v["id"],
                "planned_at": v.get("planned_at"),
            })
        if times:
            sub = " · ".join(sorted(times))
        elif ch.get("daily_target"):
            sub = f"{ch['daily_target']} video / hari"
        else:
            sub = ""
        groups.append({
            "id": f"ch{ch['id']}",
            "title_id": ch["name"],
            "title_en": ch["name"],
            "sub_id": sub,
            "sub_en": sub,
            "layout": "chips",
            "items": items,
        })
    return {
        "id": "stok-konten",
        "name_id": "Stok Konten",
        "name_en": "Content Stock",
        "icon": "film",
        "sub_id": "Isi Bank Konten kantor, tampil di sini",
        "sub_en": "The office Content Bank, shown here",
        "summary": [
            {"key": "ready", "label_id": "siap tayang", "label_en": "ready to air", "value": counts["ready"], "tone": "blue"},
            {"key": "scheduled", "label_id": "sudah terjadwal", "label_en": "scheduled", "value": counts["scheduled"], "tone": "green"},
            {"key": "awaiting", "label_id": "menunggu ACC", "label_en": "awaiting approval", "value": counts["awaiting"], "tone": "amber"},
            {"key": "on_hold", "label_id": "ditahan — stok busur", "label_en": "held — arc stock", "value": counts["on_hold"], "tone": "red"},
        ],
        "decisions": [
            {"id": "acc", "label_id": "ACC", "label_en": "Approve", "to": "ready"},
            {"id": "revisi", "label_id": "Revisi", "label_en": "Revise", "to": "in_production"},
            {"id": "tunda", "label_id": "Tunda", "label_en": "Postpone", "to": None},
        ],
        "awaiting_title_id": "MENUNGGU ACC",
        "awaiting_title_en": "AWAITING APPROVAL",
        "awaiting_empty_id": "Belum ada yang menunggu keputusan. Semua stok sudah jelas statusnya.",
        "awaiting_empty_en": "Nothing is waiting on a decision. Every stock item has a clear status.",
        "groups_title_id": "STOK PER CHANNEL",
        "groups_title_en": "STOCK BY CHANNEL",
        "groups_sub_id": "slot tayang JST",
        "groups_sub_en": "air slots in JST",
        "foot_id": "Angka dan status mengikuti Bank Konten — panel ini cuma jendela lain ke data yang sama, bukan salinan terpisah. Keputusan di kartu tercatat di PC ini, lalu diterapkan ke Bank Konten pada sinkron berikutnya.",
        "foot_en": "Counts and statuses follow the Content Bank — this panel is another window onto the same data, not a separate copy. A decision recorded on a card is applied to the Content Bank at the next sync.",
        "awaiting": awaiting_items,
        "groups": groups,
    }


def video_row(v, channel=None):
    row = {
        "id": v["id"],
        "title": v["title"],
        "status": v["status"],
        "format": v.get("format") or "video",
        "planned_at": v.get("planned_at"),
        "uploaded": bool(v.get("uploaded")),
        "scheduled": bool(v.get("scheduled")),
        "on_hold": bool(v.get("on_hold")),
        "arc_name": v.get("arc_name"),
        "arc_part": v.get("arc_part"),
    }
    if channel is not None:
        row["channel_id"] = channel["id"]
        row["channel_name"] = channel["name"]
    return row


def main():
    raw = json.load(open(sys.argv[1]))
    dash = raw.get("data", raw)
    channels = []
    awaiting = []
    ready = scheduled = on_hold = 0
    for ch in dash["channels"]:
        pipeline = [video_row(v) for v in ch.get("pipeline", [])]
        channels.append({
            "id": ch["id"],
            "name": ch["name"],
            "handle": ch.get("handle"),
            "language": ch.get("language") or "ID",
            "daily_target": ch.get("daily_target"),
            "pipeline": pipeline,
        })
        for v in ch.get("pipeline", []):
            if v.get("on_hold"):
                on_hold += 1
            elif v["status"] == "ready":
                ready += 1
            if v.get("scheduled"):
                scheduled += 1
            if v["status"] == "awaiting_verdict":
                awaiting.append(video_row(v, ch))
    totals = dash.get("totals", {})
    summary = {
        "ready": ready,
        "scheduled": scheduled,
        "awaiting": len(awaiting),
        "on_hold": on_hold,
        "pipeline": totals.get("pipeline_count", 0),
        "published": totals.get("published_count", 0),
    }
    payload = {
        "kind": "muse-hub-data",
        "version": 2,
        "exported_at": datetime.now(JST).isoformat(timespec="seconds"),
        "bank_refreshed_at": dash.get("last_refreshed_at"),
        "summary": summary,
        "awaiting": awaiting,
        "channels": channels,
        # v1.7: the same content as generic board data. The legacy
        # fields above stay — the sync consumer and older readers
        # keep working; export-microstock.mjs appends board two.
        "boards": [stok_board(channels, awaiting, summary)],
    }
    with open(sys.argv[2], "w") as f:
        json.dump(payload, f, ensure_ascii=False, indent=1)
    print("staging ok:", payload["summary"], "| awaiting:", len(awaiting),
          "| channels:", len(channels))


if __name__ == "__main__":
    main()
