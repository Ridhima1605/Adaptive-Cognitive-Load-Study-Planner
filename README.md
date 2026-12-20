<div align="center">

# 🧠 An Adaptive Cognitive Load-Aware Study Planning Framework for Personalized Learning

[![Language: Python](https://shields.io)](https://python.org)
[![Backend: Java](https://shields.io)](https://oracle.com)
[![Database: MySQL](https://shields.io)](https://mysql.com)
[![Frontend: HTML/JS](https://shields.io)]()
[![Dataset: ASSISTments](https://shields.io)]()

**A real-time, non-invasive study planner that infers learner cognitive workload from diagnostic quiz telemetry and dynamically adapts daily study schedules.**

</div>

---

## 👨‍🏫 Authors & Contributions

| Author Name | Role / Enrollment ID | Affiliation | Key Contributions |
| :--- | :--- | :--- | :--- |
| **Ridhima Goel** | `23SCSE1410265` | School of Computing Science & Engineering, Galgotias University | System architecture, MySQL schema, Java HTTP REST API (`AppServer.java`), interactive web dashboard (`index.html`), and live prototype telemetry (`S1–S13`). |
| **Saksham Sodhi** | `23SCSE1410202` | School of Computing Science & Engineering, Galgotias University | CLI mathematical formulation, adaptation rules (`R1–R5`), greedy priority scheduler, ASSISTments 2009–10 validation, and crossover statistical analysis. |
| **Rishabh Pachauri** | Mentor & Co-Author | School of Computing Science & Engineering, Galgotias University | Research supervision, methodology conceptualization, experimental design validation, and manuscript review. |

---

## 🎯 Overview & Motivation

Conventional study planners rely solely on exam deadlines and syllabus size, assuming a learner maintains constant mental energy across every session. In practice, difficult topics and accumulated fatigue trigger **cognitive overload**, leading to frustration and incomplete study blocks.

This framework solves that problem without requiring intrusive hardware sensors:
1. **Silent Behavioral Telemetry:** Captures 5 indicators during short 5-question diagnostic quizzes: error rate ($P$), normalized median latency ($T$), option retries ($R$), hint usage ($H$), and session duration ratio ($F$).
2. **Exponential Load Smoothing:** Computes the **Cognitive Load Index (CLI)** and applies exponential smoothing ($\text{Load}_{\text{after}} = 0.6 \cdot \text{CLI} + 0.4 \cdot \text{Load}_{\text{before}}$) to prevent abrupt schedule oscillations.
3. **Rule-Based Greedy Scheduling:** Triggers adaptation rules (`R1–R5`) with an **Oscillation Guard**, dynamically adjusting study block durations (`45 min` $\rightarrow$ `35 min` $\rightarrow$ `25 min`), scaling daily study capacity (`100%` $\rightarrow$ `85%` $\rightarrow$ `70%`), and reserving **20% of daily time for revision**.

---

## 🏗️ System Architecture

```mermaid
graph TD
    A[Web Dashboard & Quiz UI<br/>index.html] -->|JSON / REST API| B[Java HTTP Server<br/>AppServer.java]
    B -->|JDBC Queries| C[(MySQL Database<br/>cognitive_load_planner)]
    B --> D[CLI & Smoothing Engine<br/>5 Behavioral Features]
    D --> E[Rule Engine R1-R5 &<br/>Oscillation Guard]
    E --> F[Greedy Priority Scheduler<br/>20% Revision Reserve]
    F -->|Updated Plan & Rule Explanation| A
    G[Python Analytics Suite<br/>validate_public_data.py & run_experiments.py] -->|Statistical Validation| C
```

---

## 📊 Experimental Results & Visual Evidence

### 1. Large-Scale Public Dataset Validation (`ASSISTments 2009–2010`)
To verify that behavioral CLI predicts future performance degradation on real student data, the pipeline (`validate_public_data.py`) was run on **4,217 students** and **102,031 five-question blocks** (`98,787` consecutive block pairs):

| Evaluation Metric | Observed Result | Interpretation |
| :--- | :--- | :--- |
| **Valid Students Processed** | `4,217` | Filtered valid response latencies |
| **Total 5-Question Blocks Evaluated** | `102,031` | Complete 5-item diagnostic blocks |
| **Consecutive Block Pairs ($t \rightarrow t+1$)** | `98,787` | Evaluated sequential load impact |
| **Mean Behavioral CLI (4-Feature)** | `0.184` | Low: `81.2%` \| Moderate: `16.3%` \| High: `2.4%` |
| **Spearman Correlation ($\text{CLI}_t$ vs. $\text{Accuracy}_{t+1}$)** | **`-0.5039`** | Strong negative correlation confirming higher CLI predicts lower next-block accuracy |

<p align="center">
  <img src="results/fig1_assistments_validation.png" alt="ASSISTments 2009-10 Validation Output" width="750"/>
  <br><em>Figure 1: Terminal verification output from <code>validate_public_data.py</code> across 102,031 blocks.</em>
</p>

---

### 2. Live Prototype Telemetry & Cognitive Load Trajectory (`S1–S13`)
The integrated Java–MySQL–Web prototype was tested across **13 consecutive diagnostic sessions** (`Mean Raw CLI = 0.172`, `Mean Smoothed Load = 0.185`), verifying real-time load smoothing and rule-explanation banners:

<p align="center">
  <img src="results/fig2_live_load_trend_s1_s8.png" alt="Live Cognitive Load Trend S1-S8" width="680"/>
  <br><em>Figure 2: Real-time Cognitive Load Trend (Raw CLI vs. Smoothed Load) on the interactive web dashboard.</em>
</p>

<p align="center">
  <img src="results/fig3_live_telemetry_13_sessions.png" alt="Live MySQL Telemetry Output" width="750"/>
  <br><em>Figure 3: Live MySQL & Java REST API telemetry summary across 13 logged sessions.</em>
</p>

---

### 3. Two-Period Crossover Evaluation (`RQ1`, `RQ2`, and `RQ3`)
A controlled two-period crossover evaluation ($N = 24$ learner profiles, $144$ adaptive sessions) compared our **Adaptive Cognitive-Load-Aware Planner** against a standard **Fixed-Block Baseline**:

#### Criterion Validity (`RQ1`)
* **Smoothed CLI vs. 1–9 Mental Effort Scale:** Spearman $\rho = \mathbf{0.810}$
* **Smoothed CLI vs. NASA-TLX Score (Every 3rd Session):** Spearman $\rho = \mathbf{0.901}$
* **3-Class Load Agreement (Low / Moderate / High):** Quadratic Weighted Kappa $\kappa = \mathbf{0.782}$ *(Target $\ge 0.40$)*

#### Adaptive vs. Fixed Study Plan Outcomes (`RQ2` & `RQ3`)

| Outcome Metric | Adaptive Mean (SD) | Fixed Mean (SD) | Mean Difference ($\Delta$) | Paired $t$-Statistic | Effect Size ($d_z$) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Task Completion Rate (%)** | **`100.0%`** (`0.0`) | `93.1%` (`10.5`) | **`+6.9%`** | $t = 3.23$ | $d_z = 0.66$ |
| **Normalized Learning Gain ($g$)** | **`0.539`** (`0.093`) | `0.384` (`0.070`) | **`+0.155`** | $t = 9.36$ | $d_z = 1.91$ |
| **Mean Mental Effort (1–9 Scale)** | **`3.81`** (`1.09`) | `4.37` (`1.17`) | **`-0.56`** | $t = -4.33$ | $d_z = -0.88$ |

<p align="center">
  <img src="results/fig4_crossover_evaluation.png" alt="Crossover Evaluation Output" width="750"/>
  <br><em>Figure 4: Statistical evaluation output from <code>run_experiments.py</code> across RQ1, RQ2, and RQ3.</em>
</p>

---

## 📁 Repository Structure

```text
CognitiveLoadPlanner/
├── AppServer.java                             # Java HTTP REST API connected to MySQL via JDBC
├── index.html                                 # Interactive web dashboard, 5-question quiz logger & load trend chart
├── database_setup.sql                         # Normalized MySQL database schema (students, topics, quiz_sessions, study_plans)
├── cli_planner_demo.py                        # Core CLI math, adaptation rules (R1–R5), greedy scheduler & unit tests
├── validate_public_data.py                    # Large-scale pipeline validation on ASSISTments 2009–2010
├── run_experiments.py                         # Live MySQL log analyzer & 24-learner crossover statistical evaluation
├── export_results.py                          # Exports summary metrics and console logs to CSV/TXT format
├── README.md                                  # Interactive project documentation and reproduction guide
└── results/
    ├── fig1_assistments_validation.png        # ASSISTments 2009–10 validation output screenshot
    ├── fig2_live_load_trend_s1_s8.png         # Live dashboard Cognitive Load Trend graph
    ├── fig3_live_telemetry_13_sessions.png    # Live MySQL & Java API 13-session telemetry screenshot
    ├── fig4_crossover_evaluation.png          # 24-student crossover statistical results screenshot
    └── Experimental_Results_With_Screenshots.docx
```

---

## 🚀 Quick Start & Reproduction Guide

<details>
<summary><b>Click to expand step-by-step setup instructions</b></summary>

### Step 1: Initialize the MySQL Database
1. Open **MySQL Command Line Client** or **MySQL Workbench**.
2. Run `database_setup.sql` to create the `cognitive_load_planner` database and seed initial study topics.

### Step 2: Start the Java REST Backend & Web Dashboard
1. Download `mysql-connector-j-8.3.0.jar` and place it in the project root directory.
2. Set your local MySQL password (`DB_PASS`) in `AppServer.java`.
3. Compile and start the server:
   ```bash
   javac -cp ".;mysql-connector-j-8.3.0.jar" AppServer.java
   java -cp ".;mysql-connector-j-8.3.0.jar" AppServer
   ```
4. Open **`http://localhost:8080`** in your browser to take diagnostic quizzes and view live schedule updates.

### Step 3: Run Python Verification & Evaluation Scripts
* **Core Algorithm & Edge-Case Unit Tests:**
  ```bash
  python cli_planner_demo.py
  ```
* **ASSISTments 2009–10 Dataset Validation** *(place `skill_builder_data.csv` as `assistments.csv` in the root folder)*:
  ```bash
  python validate_public_data.py
  ```
* **Live Telemetry & Crossover Statistical Evaluation:**

