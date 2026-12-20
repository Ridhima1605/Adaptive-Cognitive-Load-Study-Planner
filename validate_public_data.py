import os
import csv
import math
import statistics
from collections import defaultdict

def clip(val, min_val=0.0, max_val=1.0):
    return max(min_val, min(val, max_val))

def spearman_correlation(x, y):
    n = len(x)
    if n < 2:
        return 0.0
    
    def get_ranks(arr):
        sorted_idx = sorted(range(n), key=lambda i: arr[i])
        ranks = [0.0] * n
        i = 0
        while i < n:
            j = i
            while j + 1 < n and arr[sorted_idx[j + 1]] == arr[sorted_idx[i]]:
                j += 1
            avg_rank = (i + j) / 2.0 + 1.0
            for k in range(i, j + 1):
                ranks[sorted_idx[k]] = avg_rank
            i = j + 1
        return ranks

    rx = get_ranks(x)
    ry = get_ranks(y)
    
    mean_rx = sum(rx) / n
    mean_ry = sum(ry) / n
    
    num = sum((rx[i] - mean_rx) * (ry[i] - mean_ry) for i in range(n))
    den_x = sum((rx[i] - mean_rx) ** 2 for i in range(n))
    den_y = sum((ry[i] - mean_ry) ** 2 for i in range(n))
    
    if den_x == 0 or den_y == 0:
        return 0.0
    return num / math.sqrt(den_x * den_y)

def run_assistments_validation(csv_path="assistments.csv"):
    print("\n--- ASSISTments 2009-10 Pipeline & Predictive Check (Pure Python) ---")
    if not os.path.exists(csv_path):
        print(f"[Error] '{csv_path}' file folder mein nahi mili! Naam check karein.")
        return

    print(f"Reading '{csv_path}'... (Thoda time lag sakta hai agar file badi hai)")
    user_records = defaultdict(list)
    
    with open(csv_path, mode="r", encoding="latin1", errors="ignore") as f:
        reader = csv.DictReader(f)
        for row in reader:
            try:
                ms = float(row.get("ms_first_response", -1))
                if ms <= 0:
                    continue
                
                uid = row["user_id"]
                correct = float(row.get("correct", 0))
                attempts = float(row.get("attempt_count", 1))
                hints = float(row.get("hint_count", 0))
                
                # Table 1 Data Dictionary Rules
                t_sec = min(ms / 1000.0, 135.0)
                c_i = 1.0 if (correct == 1.0 and hints == 0.0) else 0.0
                k_i = min(attempts, 3.0)
                h_i = 1.0 if hints > 0.0 else 0.0
                
                user_records[uid].append((t_sec, c_i, k_i, h_i))
            except (ValueError, KeyError):
                continue

    print(f"Total Valid Students Found: {len(user_records)}")
    
    cli_list = []
    next_acc_list = []
    all_cli = []
    
    # Har student ke records ko 5-question blocks mein baantein
    for uid, records in user_records.items():
        num_blocks = len(records) // 5
        if num_blocks < 2:
            continue
            
        student_blocks = []
        for b in range(num_blocks):
            block = records[b*5 : (b+1)*5]
            t_vals = [q[0] for q in block]
            c_vals = [q[1] for q in block]
            k_vals = [q[2] for q in block]
            h_vals = [q[3] for q in block]
            
            A = sum(c_vals) / 5.0
            P = 1.0 - A
            T = clip((statistics.median(t_vals) / 45.0) - 1.0)
            R = clip(((sum(k_vals) / 5.0) - 1.0) / 2.0)
            H = sum(h_vals) / 5.0
            
            # Fatigue F absent hai, isliye 4 features par equal weight 0.25
            cli_no_f = 0.25 * (P + T + R + H)
            student_blocks.append((cli_no_f, A))
            all_cli.append(cli_no_f)
            
        # Block b ka CLI vs Block b+1 ki Accuracy compare karein
        for b in range(len(student_blocks) - 1):
            cli_list.append(student_blocks[b][0])
            next_acc_list.append(student_blocks[b+1][1])

    rho = spearman_correlation(cli_list, next_acc_list)
    
    # Low / Moderate / High distribution count
    low_cnt = sum(1 for x in all_cli if x < 0.35)
    mod_cnt = sum(1 for x in all_cli if 0.35 <= x <= 0.65)
    high_cnt = sum(1 for x in all_cli if x > 0.65)
    total_blocks = len(all_cli)

    print("\n================ RESULTS SUMMARY ================")
    print(f"Total 5-Question Blocks Processed : {total_blocks}")
    print(f"Total Consecutive Block Pairs     : {len(cli_list)}")
    print(f"Mean CLI (without F)              : {statistics.mean(all_cli):.3f}")
    print(f"Load Distribution                 : Low={low_cnt} ({low_cnt/total_blocks*100:.1f}%), Moderate={mod_cnt} ({mod_cnt/total_blocks*100:.1f}%), High={high_cnt} ({high_cnt/total_blocks*100:.1f}%)")
    print(f"Spearman Correlation (rho)        : {rho:.4f}")
    print("=================================================")
    print("Note: Negative rho confirms that higher CLI in Block t predicts lower accuracy in Block t+1.")

if __name__ == "__main__":
    run_assistments_validation()
