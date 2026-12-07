"""
Synthetic Indian-style transaction generator. ALL OUTPUT IS SAMPLE DATA.

Merchant names are real public brand names used purely as realistic labels; every
transaction, amount and date is randomly generated - nothing here is a real person's
financial record. Rows carry origin='demo' so the app can never confuse them with
detected transactions.
"""
from __future__ import annotations

import numpy as np
import pandas as pd

# category -> (merchant variants, median amount INR, lognormal sigma, avg txns/day, hour weights)
SPEC = {
    "Food & Dining": (["Swiggy", "Zomato", "Domino's Pizza", "Chai Point", "Starbucks", "McDonald's", "Burger King", "Barbeque Nation", "Paradise Biryani"], 320, 0.55, 0.9, "meal"),
    "Groceries": (["BigBasket", "Blinkit", "Zepto", "DMart", "Reliance Smart", "More Supermarket", "Local Kirana Store"], 650, 0.6, 0.45, "day"),
    "Transport": (["Uber", "Ola", "Rapido", "PMPML Bus Pass", "Pune Metro", "FASTag Recharge"], 140, 0.6, 0.6, "commute"),
    "Fuel": (["HP Petrol Pump", "Indian Oil", "Bharat Petroleum", "Shell Fuel Station"], 1200, 0.35, 0.12, "day"),
    "Shopping": (["Amazon", "Flipkart", "Myntra", "Ajio", "Nykaa", "Decathlon", "Croma"], 1100, 0.8, 0.2, "eve"),
    "Bills & Utilities": (["Jio Recharge", "Airtel Postpaid", "MSEDCL Electricity", "Mahanagar Gas", "ACT Fibernet", "Tata Power"], 700, 0.5, 0.0, "day"),
    "Entertainment": (["Netflix", "Spotify", "BookMyShow", "Hotstar", "PVR Cinemas", "Inox"], 350, 0.6, 0.1, "eve"),
    "Health": (["Apollo Pharmacy", "1mg", "PharmEasy", "MedPlus", "City Diagnostics Lab"], 450, 0.7, 0.08, "day"),
    "Education": (["Udemy", "Coursera", "Unacademy", "Bookstore Pune"], 900, 0.6, 0.04, "day"),
    "Travel": (["MakeMyTrip", "IRCTC", "RedBus", "Goibibo", "OYO Rooms"], 1800, 0.7, 0.05, "day"),
    "Rent & EMI": (["Monthly Rent Landlord", "HDFC Home Loan EMI", "Bajaj Finserv EMI"], 14000, 0.35, 0.0, "day"),
    "Transfers": (["Rahul Sharma", "Priya Patil", "Amit Kulkarni", "Sneha Iyer"], 500, 0.9, 0.12, "day"),
}
SUFFIXES = ["", "", "", " PUNE", " MUMBAI", " BLR", "*ORDER", " UPI", " PVT LTD", " ONLINE"]
HOURS = {
    "meal": [0,0,0,0,0,0,0,1,3,2,1,2,4,4,2,1,1,2,3,4,5,5,3,1],
    "day": [0,0,0,0,0,0,1,2,3,4,5,5,5,5,5,5,4,4,3,2,1,0,0,0],
    "eve": [0,0,0,0,0,0,0,0,1,1,2,2,3,3,3,3,4,5,6,7,7,6,4,2],
    "commute": [0,0,0,0,0,1,2,5,7,5,2,1,1,1,1,1,2,4,7,6,3,2,1,0],
}


def _augment(rng, name: str) -> str:
    s = name.upper() if rng.random() < 0.45 else name
    return s + SUFFIXES[rng.integers(len(SUFFIXES))]


def generate(start="2025-04-01", end="2025-09-30", seed=42, anomaly_rate=0.03) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    days = pd.date_range(start, end, freq="D")
    rows = []
    for day in days:
        for cat, (merchants, median, sigma, rate, hour_kind) in SPEC.items():
            if cat == "Rent & EMI":
                if day.day == 3:
                    n = 1
                elif day.day == 7 and rng.random() < 0.9:
                    n = 1
                else:
                    n = 0
            elif cat == "Bills & Utilities":
                n = int(day.day in (5, 12, 20) and rng.random() < 0.7)
            else:
                lam = 2.4 * rate * (1.4 if (day.dayofweek >= 5 and cat in ("Food & Dining", "Entertainment", "Shopping")) else 1.0)
                n = rng.poisson(lam)
            for _ in range(n):
                w = np.array(HOURS.get(hour_kind, HOURS["day"]), float) + 0.05
                hour = int(rng.choice(24, p=w / w.sum()))
                base = merchants[rng.integers(len(merchants))]
                amount = float(np.round(rng.lognormal(np.log(median), sigma), 0 if median > 3000 else 2))
                ts = day + pd.Timedelta(hours=hour, minutes=int(rng.integers(60)), seconds=int(rng.integers(60)))
                kind = "refund" if (rng.random() < 0.01 and cat in ("Shopping", "Food & Dining")) else "debit"
                rows.append((ts, _augment(rng, base), base, max(amount, 5.0), cat, kind, 0))
    df = pd.DataFrame(rows, columns=["timestamp", "merchant", "base_merchant", "amount", "category", "kind", "is_injected_anomaly"])

    # inject anomalies: very large amounts, or large late-night purchases
    debit_idx = df.index[(df.kind == "debit") & (~df.category.isin(["Rent & EMI", "Bills & Utilities"]))]
    n_anom = int(len(df) * anomaly_rate)
    for i in rng.choice(debit_idx, size=n_anom, replace=False):
        if rng.random() < 0.65:
            df.loc[i, "amount"] = round(df.loc[i, "amount"] * rng.uniform(6, 15), 2)
        else:
            ts = df.loc[i, "timestamp"].normalize() + pd.Timedelta(hours=int(rng.integers(2, 5)), minutes=int(rng.integers(60)))
            df.loc[i, "timestamp"] = ts
            df.loc[i, "amount"] = round(df.loc[i, "amount"] * rng.uniform(3, 6), 2)
        df.loc[i, "is_injected_anomaly"] = 1
    df = df.sort_values("timestamp").reset_index(drop=True)
    df.insert(0, "txn_id", [f"SYN-{i:06d}" for i in range(1, len(df) + 1)])
    df["origin"] = "demo"
    return df


if __name__ == "__main__":
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else "ml/data/synthetic_transactions.csv"
    d = generate()
    d.to_csv(out, index=False)
    print(f"wrote {len(d)} SAMPLE rows to {out}")
