# Pocket Manager — Personal Finance OS (Android)

**Pocket Manager** is an offline-first, multi-profile Personal Finance OS for Android built with **Kotlin**, **Jetpack Compose (Material 3)**, and **Room SQLite**. It unifies accounts, income/expense/transfer ledgers, hierarchical budgets, split group settlements, debt tracking with SMS/WhatsApp reminders, recurring payments/EMIs, savings goals, auto-detected bank/UPI alerts, and personal productivity tools (notes, checklists, to-dos, reminders) into a single private workspace.

---

## 📲 Download Installable Android APK (সরাসরি APK ডাউনলোড করুন)

GitHub রিপোজিটরি থেকে সরাসরি আপনার ফোনে বা কম্পিউটারে APK ফাইলটি ডাউনলোড করতে নিচের যেকোনো একটি পদ্ধতি ব্যবহার করুন:

### পদ্ধতি ১: সরাসরি ফাইল থেকে ১-ক্লিকে ডাউনলোড (সবচেয়ে সহজ)
এই প্রজেক্টের ভেতরেই সর্বশেষ বিল্ড করা **`PocketManager.apk`** এবং **`releases/PocketManager-v1.0.apk`** যুক্ত করে দেওয়া আছে:
1. আপনার GitHub রিপোজিটরিতে গিয়ে **[`PocketManager.apk`](./PocketManager.apk)** অথবা **[`releases/PocketManager-v1.0.apk`](./releases/PocketManager-v1.0.apk)** ফাইলটিতে ক্লিক করুন।
2. ডানদিকের **`Download raw file`** (ডাউনলোড আইকন) বা **`View raw`** বাটনে ট্যাপ করলেই সরাসরি আপনার ফোনে `PocketManager.apk` ডাউনলোড হয়ে যাবে।

### পদ্ধতি ২: GitHub Releases অথবা Actions থেকে ডাউনলোড
এই প্রজেক্টে **GitHub Actions** (`.github/workflows/build-apk.yml`) কনফিগার করা আছে:
- **Releases থেকে:** আপনার GitHub রিপোজিটরির ডানপাশে **`Releases`** সেকশনে গেলে **`Pocket Manager — Latest Installable APK`** দেখতে পাবেন, সেখান থেকে `PocketManager.apk` বা `app-debug.apk` ডাউনলোড করতে পারবেন।
- **Actions থেকে:** রিপোজিটরির উপরের **`Actions`** ট্যাবে গিয়ে সর্বশেষ **`Build Android APK`** ওয়ার্কফ্লো রানে ক্লিক করুন এবং নিচে **`Artifacts`** সেকশন থেকে **`PocketManager-APK`** ডাউনলোড করুন।

---

## ✨ Key Features

- **Multi-Profile Workspaces (`Personal`, `Business`, `Family`, `Store`, `Wallet`)**:
  - Maintain completely isolated SQLite databases per profile.
  - 1-tap profile switching from the Dashboard header or Settings without data mixing.
- **Accounts & Real-Time Ledger Synchronization**:
  - Track Cash, Bank, Mobile/UPI Wallets, and Credit/Savings accounts.
  - Unified balance engine synchronizing Transactions, Transfers, Goal Deposits/Withdrawals/Spends, Debt Principals & Repayments, and Split Group Expenses & Settlements.
- **Hierarchical Categories & Smart Budgets**:
  - Main and sub-categories with custom colors and icons.
  - Event and monthly budgets with over-budget alerts and category-level progress bars.
- **Debts & Dues + Split Groups**:
  - Track money lent (Receivable) and borrowed (Payable) with partial payment history and direct SMS/WhatsApp reminders.
  - Multi-member group expense splitting (equal/custom shares) and 1-tap settlement tracking.
- **Recurring Payments & Savings Goals**:
  - Manage subscriptions, EMIs, and insurance premiums with automatic installment progress and rollback protection.
  - Dedicated savings goals with deposit, withdraw, and direct spend workflows.
- **Smart Bank/UPI Notification Parser & Personal Tools**:
  - On-device notification parser to detect bank/UPI debit & credit alerts for 1-tap ledger confirmation.
  - Built-in Checklists (with cost calculator), Notes, To-dos, and Reminders.
- **Data Management, JSON Backup/Restore & PDF/CSV Reports**:
  - Full JSON backup and restore, printable HTML/PDF & CSV exports, selective module data clearing, and full factory reset.

---

## 🛠️ Tech Stack

- **Language:** Kotlin
- **UI Framework:** Jetpack Compose (Material Design 3) + Custom 3D Tactile Theme
- **Database:** Room SQLite (`version = 7` with automatic schema migrations & multi-DB instance manager)
- **Architecture:** MVVM (`PocketManagerViewModel` + pure functional `FinanceEngine`)
