import statistics

def clip(val, min_val=0.0, max_val=1.0):
    return max(min_val, min(val, max_val))

def calculate_cli(t_list, c_list, k_list, h_list, t_ref, dur, dur_usual, load_before=None, weights=(0.20, 0.20, 0.20, 0.20, 0.20)):
    n = len(c_list)
    if n == 0:
        return {"CLI": 0.0, "Smoothed_Load": load_before or 0.0, "Level": "Low"}

    clean_t = [min(t, 3 * t_ref) if t is not None else t_ref for t in t_list]
    
    A = sum(c_list) / n
    P = 1.0 - A
    T = clip((statistics.median(clean_t) / t_ref) - 1.0)
    R = clip((sum(min(k, 3) for k in k_list) / n - 1.0) / 2.0)
    H = sum(h_list) / n
    F = clip(((dur / dur_usual) - 1.0) / 0.5) if dur_usual > 0 else 0.0

    w_p, w_t, w_r, w_h, w_f = weights
    cli = (w_p * P) + (w_t * T) + (w_r * R) + (w_h * H) + (w_f * F)

    if load_before is None:
        smoothed_load = cli
    else:
        smoothed_load = (0.6 * cli) + (0.4 * load_before)

    if smoothed_load < 0.35:
        level = "Low"
    elif smoothed_load <= 0.65:
        level = "Moderate"
    else:
        level = "High"

    return {
        "features": {"P": round(P, 3), "T": round(T, 3), "R": round(R, 3), "H": round(H, 3), "F": round(F, 3)},
        "CLI": round(cli, 3),
        "Smoothed_Load": round(smoothed_load, 3),
        "Level": level
    }

def get_recommendation_rule(min_days_to_exam, max_repeated_errors, load_level, prev_load_level, accuracy):
    if min_days_to_exam <= 3:
        return "R1: Exam within 3 days -> Stop adding new low-priority topics; focus on weak topics and revision."
    if max_repeated_errors >= 3:
        return "R2: 3+ repeated errors -> Add targeted revision and easier practice before any new content."
    if load_level != prev_load_level:
        return "No Rule (Oscillation Guard) -> Load level changed; keep plan steady to avoid jumping around."
    if load_level == "High":
        if accuracy < 0.60:
            return "R3a: High load & Acc < 60% -> Make tasks easier, split topic into 20-30 min parts, add hints."
        else:
            return "R3b: High load & Acc >= 60% -> Keep topics, shorten sessions, add a break."
    if load_level == "Moderate":
        return "R4: Moderate load -> Carry on with the plan and keep watching."
    if load_level == "Low" and accuracy > 0.80:
        return "R5: Low load & Acc > 80% -> Raise difficulty one level or bring next topic forward."
    return "No rule applies -> Plan stays unchanged."

def generate_daily_plan(topics, h_max, load_level):
    if h_max <= 0:
        return {"status": "Zero hours available", "plan": []}

    base_hours_map = {1: 1.0, 2: 1.5, 3: 2.0}
    topic_pool = []
    for t in topics:
        h_j = base_hours_map[t["d"]]
        r_j = h_j * (1.0 - t["m"])
        topic_pool.append({
            "name": t["name"],
            "subject": t["subject"],
            "r": r_j,
            "D": t["D"],
            "w": t.get("w", 1.0)
        })

    load_config = {
        "Low":      {"f": 1.00, "block": 45},
        "Moderate": {"f": 0.85, "block": 35},
        "High":     {"f": 0.70, "block": 25}
    }
    
    f = load_config[load_level]["f"]
    block_min = load_config[load_level]["block"]
    
    total_capacity_min = round(h_max * 60 * f)
    revision_min = round(total_capacity_min * 0.20)
    study_min_left = total_capacity_min - revision_min

    plan_blocks = []
    
    while study_min_left >= block_min:
        active_topics = [t for t in topic_pool if t["r"] > 0.001]
        if not active_topics:
            break
            
        for t in active_topics:
            t["priority"] = (t["w"] * t["r"]) / max(t["D"], 1)
            
        active_topics.sort(key=lambda x: (x["priority"], x["r"]), reverse=True)
        chosen = next(iter(active_topics))

        
        plan_blocks.append(f"{chosen['name']} ({block_min} min)")
        chosen["r"] = max(0.0, chosen["r"] - (block_min / 60.0))
        study_min_left -= block_min

    return {
        "Load_Level": load_level,
        "Total_Capacity_Min": total_capacity_min,
        "Revision_Reserved_Min": revision_min,
        "Block_Size_Min": block_min,
        "Schedule": plan_blocks,
        "Unused_Study_Min": study_min_left
    }

if __name__ == "__main__":
    print("=== TEST 1: REPRODUCING TABLE 3 (CLI WORKED EXAMPLE) ===")
    t_vals = list((38, 52, 61, 70, 44))
    c_vals = list((1, 0, 1, 0, 0))
    k_vals = list((1, 3, 1, 2, 3))
    h_vals = list((0, 1, 0, 1, 1))
    
    res_table3 = calculate_cli(t_vals, c_vals, k_vals, h_vals, t_ref=45, dur=32, dur_usual=25, load_before=0.40)
    print("Features:", res_table3["features"])
    print(f"CLI: {res_table3['CLI']} (Expected: 0.483)")
    print(f"Smoothed Load: {res_table3['Smoothed_Load']} -> {res_table3['Level']} (Expected: 0.450 -> Moderate)\n")

    print("=== TEST 2: REPRODUCING TABLE 4 & 5 (STUDY PLANNER) ===")
    sample_topics = [
        {"name": "Calculus", "subject": "Math",    "d": 3, "m": 0.30, "D": 6},
        {"name": "Algebra",  "subject": "Math",    "d": 2, "m": 0.60, "D": 6},
        {"name": "Optics",   "subject": "Physics", "d": 2, "m": 0.40, "D": 3},
        {"name": "Waves",    "subject": "Physics", "d": 1, "m": 0.70, "D": 3}
    ]
    
    plan_mod = generate_daily_plan(sample_topics, h_max=3, load_level="Moderate")
    print("Moderate Load Plan:", plan_mod)
    
    plan_high = generate_daily_plan(sample_topics, h_max=3, load_level="High")
    print("High Load Plan:    ", plan_high, "\n")

    print("=== TEST 3: EDGE CASES & RULES CHECK ===")
    urgent_topics = [{"name": "Optics", "subject": "Physics", "d": 2, "m": 0.40, "D": 0}]
    print("Exam Today (D=0):", generate_daily_plan(urgent_topics, h_max=2, load_level="Low")["Schedule"])
    print("Zero Hours (Hmax=0):", generate_daily_plan(sample_topics, h_max=0, load_level="Low")["status"])
    
    res_missing = calculate_cli(list((38, None, 61, 70, 44)), c_vals, k_vals, h_vals, 45, 32, 25)
    print("Missing Response Time CLI:", res_missing["CLI"])
    
    rule = get_recommendation_rule(min_days_to_exam=5, max_repeated_errors=1, load_level="High", prev_load_level="High", accuracy=0.40)
    print("Fired Rule Example:", rule)
