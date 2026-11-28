# ♻️ SortIt

<p align="center">
  <strong>Smart Campus Waste Segregation, Eco Analytics & Civic Task Management Platform</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026%E2%80%9335)-green.svg?style=flat-square" alt="Android Version" />
  <img src="https://img.shields.io/badge/Language-Kotlin%202.0-purple.svg?style=flat-square" alt="Kotlin" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%2F%20Material%203-blue.svg?style=flat-square" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Architecture-MVVM%20%2B%20Clean%20Architecture-orange.svg?style=flat-square" alt="Architecture" />
  <img src="https://img.shields.io/badge/Database-Room%20(KSP)%20%2B%20Firestore-red.svg?style=flat-square" alt="Database" />
  <img src="https://img.shields.io/badge/License-MIT-lightgrey.svg?style=flat-square" alt="License" />
</p>

---

## 📖 Overview

**SortIt** is a full-featured, modern Android application engineered to solve civic and campus waste management challenges. Built 100% in Kotlin with **Jetpack Compose** and **Material 3**, SortIt combines machine-learning-assisted waste classification, real-time smart bin fault and level monitoring, role-based workflows (Student, Worker, Admin), and personal carbon/resource footprint calculations into an intuitive, responsive mobile experience.

---

## 🌟 Key Features

### 🎓 1. Student / Citizen Portal
- **Campus Smart Bin Locator:** Real-time visual locator for campus waste bins displaying current fill level and operational status (`NORMAL`, `FULL`, `FAULTY`).
- **Fault Reporting & Bin Protection:** Citizens can report faulty bins directly from the map. When a bin is marked as faulty, safety guards prevent improper fill/unfill operations until a sanitation worker inspects and resolves the fault.
- **Eco Calculator:** Interactive, fully responsive ecological calculator allowing students to calculate projected plastic/paper diverted, energy saved, and personal carbon footprint reductions.
- **AI-Powered Waste Classifier:** Integrated ML Kit image labeling and Google Gemini AI to analyze waste photos, categorize materials (Plastic, Organic, Paper, Metal, E-Waste), and display proper recycling guidance.
- **Civic Issue Reporting:** Submit issues with photos, automatic GPS location tagging, and severity ratings.
- **Issue Tracking & Feedback:** Live progress timeline (`Submitted` → `In Progress` → `Resolved`) with citizen ratings upon resolution.

### 👷 2. Sanitation Worker Portal
- **Task & Incident Queue:** View assigned maintenance tickets, full bin alerts, and reported bin faults in a dedicated, high-efficiency interface.
- **Real-Time Bin Status Synchronization:** Resolving a fault or emptying a bin updates both local Room storage and Cloud Firestore immediately, reflecting in real time on student and worker dashboards.
- **Resolution Workflow:** Add on-site resolution notes, photo proofs, and update status in one tap.
- **Performance Metrics:** Real-time counters showing bins serviced, faults cleared, and ongoing duties.

### 🛡️ 3. Campus Administrator Portal
- **City & Campus Analytics:** Bird's-eye metrics on overall civic health, active vs. resolved complaints, bin fault frequencies, and budget allocation.
- **Workforce Management:** Assign issues to specific employees based on proximity and category.
- **Multi-Role User Governance:** Strict Role-Based Access Control (RBAC) preventing unauthorized privilege escalation.
- **Audit & History:** Comprehensive logging of all campus waste events and citizen reports.

---

## 🏗️ Technical Architecture

SortIt adheres to **Clean Architecture** and the **MVVM (Model-View-ViewModel)** design pattern with unidirectional data flow (UDF).

```
┌────────────────────────────────────────────────────────┐
│                   UI Layer (Compose)                   │
│   Screens  •  Components  •  ViewModels  •  StateFlow  │
└───────────────────────────▲────────────────────────────┘
                            │
┌───────────────────────────┴────────────────────────────┐
│                    Domain Layer                        │
│       RBAC Rules  •  Use Cases  •  Domain Models       │
└───────────────────────────▲────────────────────────────┘
                            │
┌───────────────────────────┴────────────────────────────┐
│                     Data Layer                         │
│   Repositories  •  SessionManager  •  DataStore Prefs  │
│  ┌──────────────────────┐    ┌──────────────────────┐  │
│  │   Room Local DB      │    │  Firebase Firestore  │  │
│  │ (SortItDatabase/KSP) │    │   (Cloud Realtime)   │  │
│  └──────────────────────┘    └──────────────────────┘  │
└────────────────────────────────────────────────────────┘
```

### 🔒 Security & Data Isolation
- **Multi-User Data Isolation:** Sessions are strictly keyed to the authenticated user ID (`uid`), preventing cross-account data leaks in multi-user environments.
- **RBAC Validation:** Navigation routes and state mutations are guarded by explicit role checks (`Student`, `Worker`, `Admin`).
- **Credential Protection:** All sensitive credentials, signing keys, and environment properties are excluded from version control via [.gitignore](.gitignore).

---

## 🛠️ Tech Stack & Libraries

| Category | Technology |
|---|---|
| **Language** | [Kotlin 2.0](https://kotlinlang.org/) |
| **UI Framework** | [Jetpack Compose](https://developer.android.com/jetpack/compose) with [Material 3](https://m3.material.io/) |
| **Architecture** | MVVM + Repository Pattern + Kotlin Coroutines & Flow |
| **Local Persistence** | [Room Database](https://developer.android.com/training/data-storage/room) via Google KSP |
| **Preferences** | [AndroidX DataStore](https://developer.android.com/topic/libraries/architecture/datastore) |
| **Backend & Auth** | [Firebase Authentication](https://firebase.google.com/products/auth) & [Cloud Firestore](https://firebase.google.com/products/firestore) |
| **AI / ML** | Google Gemini AI & Google ML Kit Image Labeling |
| **Image Loading** | [Coil Compose](https://coil-kt.github.io/coil/) |
| **Navigation** | Navigation Compose with type-safe routing arguments |
| **Testing** | JUnit 4, Kotlin Test, Compose UI Test Runner |

---

## 📂 Project Structure

```
SortIt/
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/sortit/app/
│   │   │   │   ├── ai/            # AI waste categorization & description generation
│   │   │   │   ├── data/          # Room DB, DAOs, Entities, Repositories, Preferences
│   │   │   │   ├── model/         # User roles, bin models, complaint models
│   │   │   │   ├── navigation/    # App navigation graph & screen route definitions
│   │   │   │   ├── ui/
│   │   │   │   │   ├── components/# Reusable UI widgets (Buttons, Badges, Pickers)
│   │   │   │   │   ├── screens/   # Role dashboards, Eco Calculator, Bin Locator
│   │   │   │   │   ├── theme/     # Material 3 colors, typography, and shapes
│   │   │   │   │   └── viewmodel/ # ViewModels handling state & business logic
│   │   │   │   ├── util/          # Schedulers, notification & permission helpers
│   │   │   │   ├── MainActivity.kt
│   │   │   │   └── SortItApp.kt
│   │   │   ├── res/               # Vector drawables, mipmaps, strings, XML configs
│   │   │   └── AndroidManifest.xml
│   │   └── test/                  # Unit and RBAC validation test suites
│   └── build.gradle.kts
├── gradle/
├── build.gradle.kts
├── settings.gradle.kts
├── .gitignore
└── README.md
```

---

## 🚀 Getting Started

### Prerequisites
- **Android Studio:** Ladybug (2024.2+) or Iguana (2023.2+)
- **JDK:** OpenJDK 17 or higher
- **Android SDK:** Compile SDK 35, Target SDK 34, Minimum SDK 26
- **Firebase Project:** Configured with Email/Password Authentication & Cloud Firestore

### Installation & Setup

1. **Clone the repository:**
   ```bash
   git clone https://github.com/storm309/-SortIt-Smart-Waste-Management.git
   cd -SortIt-Smart-Waste-Management
   ```

2. **Add Firebase Configuration:**
   - Download your `google-services.json` from the [Firebase Console](https://console.firebase.google.com/).
   - Place the file in the `app/` directory:
     ```
     app/google-services.json
     ```

3. **Configure Local Properties:**
   Ensure `local.properties` in the project root specifies your Android SDK directory:
   ```properties
   sdk.dir=C\:\\Users\\<YourUsername>\\AppData\\Local\\Android\\Sdk
   ```

4. **Build and Run:**
   - Open the project in Android Studio.
   - Run Gradle sync.
   - Build and deploy to an emulator (API 26+) or a physical device:
     ```bash
     ./gradlew assembleDebug
     ```

---

## 🧪 Testing

Execute the test suites via Gradle:

```bash
# Run all unit and RBAC tests
./gradlew testDebugUnitTest
```

---

## 🛡️ Git & Security Hygiene

Before pushing commits:
- Ensure no sensitive keys (`*.jks`, `google-services.json`, `local.properties`, `*.env`) are tracked by Git.
- Confirm the build passes cleanly: `./gradlew check`.
- Verified `.gitignore` covers all Android Studio, Gradle, Kotlin compiler, and credential artifacts.

---

## 📄 License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

<p align="center">
  <strong>SortIt</strong> — <em>Sort Responsibly, Track Efficiently, Protect Sustainably.</em>
</p>
