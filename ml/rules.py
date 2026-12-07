"""High-precision keyword rules for categorisation (no ML dependencies)."""
import re
from typing import Optional

RULES = {
    "Food & Dining": ["swiggy", "zomato", "domino", "pizza", "mcdonald", "kfc", "burger", "cafe",
                      "chai", "restaurant", "biryani", "starbucks", "bakery", "dhaba", "eatfit"],
    "Groceries": ["bigbasket", "blinkit", "zepto", "dmart", "d mart", "reliance smart", "more retail",
                  "grocer", "kirana", "instamart", "supermarket", "vegetable", "milk"],
    "Transport": ["uber", "ola", "rapido", "metro", "pmpml", "auto", "cab", "taxi", "bus pass", "fastag"],
    "Fuel": ["petrol", "diesel", "fuel", "hpcl", "bpcl", "indian oil", "iocl", "shell"],
    "Shopping": ["amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "decathlon", "lifestyle",
                 "croma", "reliance digital"],
    "Bills & Utilities": ["jio", "airtel", "vodafone", "vi prepaid", "bsnl", "electricity", "msedcl",
                          "tata power", "gas", "water bill", "broadband", "act fibernet", "recharge", "dth"],
    "Entertainment": ["netflix", "spotify", "hotstar", "bookmyshow", "prime video", "sonyliv", "pvr",
                      "inox", "gaana", "youtube"],
    "Health": ["pharmacy", "apollo", "1mg", "pharmeasy", "medplus", "clinic", "hospital", "diagnostic",
               "lab", "dental"],
    "Education": ["udemy", "coursera", "unacademy", "byju", "school", "college", "tuition", "exam fee",
                  "books"],
    "Travel": ["makemytrip", "irctc", "redbus", "goibibo", "cleartrip", "indigo", "air india", "hotel",
               "oyo", "airbnb"],
    "Rent & EMI": ["rent", "emi", "loan", "landlord", "housing society", "maintenance"],
}
_COMPILED = {c: re.compile(r"(?<![a-z0-9])(?:%s)(?![a-z0-9])" % "|".join(re.escape(k) for k in kws), re.I)
             for c, kws in RULES.items()}


def rule_category(merchant: Optional[str]) -> Optional[str]:
    if not merchant:
        return None
    for cat, rx in _COMPILED.items():
        if rx.search(merchant):
            return cat
    return None


def categorize_rules(merchant: Optional[str]) -> str:
    return rule_category(merchant) or "Others"
