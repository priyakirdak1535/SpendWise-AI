"""Shared category definitions (single source of truth for app, backend and ML)."""

CATEGORIES = (
    "Food & Dining", "Groceries", "Transport", "Fuel", "Shopping",
    "Bills & Utilities", "Entertainment", "Health", "Education",
    "Travel", "Rent & EMI", "Transfers", "Others",
)
NON_SPEND_CATEGORY = "Income"          # used for detected credits; never counted as spending
FIXED_CATEGORIES = ("Rent & EMI", "Bills & Utilities")   # normally part of "fixed expenses"
DISCRETIONARY = ("Food & Dining", "Shopping", "Entertainment", "Travel", "Others")
ESSENTIAL = ("Groceries", "Transport", "Fuel", "Health", "Education")
