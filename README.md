# HallSync · University of Kelaniya

HallSync helps University of Kelaniya students view timetables, lecturers request halls, and administrators review accounts and bookings. It runs as a **Java Swing desktop application** with a Java backend, JDBC and MySQL. Maven builds the application.

![HallSync Swing administrator overview](.github/assets/hallsync-dark.webp)

[Light-mode overview](.github/assets/hallsync-light.webp) · [Report charts](.github/assets/hallsync-reports.webp) · [Password recovery and department dropdown](.github/assets/hallsync-recovery.webp)

The screenshots use sample accounts and reservations.

Use **Light mode** or **Dark mode** to switch themes. Enable **Reduce motion** beside it to turn off interface animations. HallSync saves both preferences on this computer.

## Start or update

On the default branch, **`main`**, use **Code → Download ZIP** to get the current Swing application, this guide and the SQL installer. [Download HallSync ZIP](https://github.com/mohamedrizee2005-ship-it/HallSync-Lecture-Hall-Booking-System/archive/refs/heads/main.zip)

| What do you want to do? | Open this guide |
| --- | --- |
| Run HallSync on a laptop for the first time | [First-time setup — Windows](#first-time-setup-windows) |
| Run HallSync on an Apple Silicon or Intel Mac | [Run on macOS](#run-on-macos) |
| Install a newer GitHub version on the same laptop | [Update an existing installation](#update-an-existing-installation) |
| Fix a connection or understand which password to use | [Connection help](#connection-help) |
| Reset a forgotten HallSync password | [Recover a HallSync account](#recover-a-hallsync-account) |
| Try the full booking workflow after setup | [Check all three roles](#step-8-check-all-three-roles) |

## First-time setup (Windows)

These steps are for Windows 10/11. Open **Command Prompt** and check what you have installed.

```cmd
java -version
javac -version
mvn -version
```

| You need | What to check |
| --- | --- |
| **Java JDK** | Both Java commands return a version of 21 or later. HallSync was verified on Java 21 and 26. |
| **Apache Maven 3** | `mvn -version` returns a Maven version and shows that Maven is using JDK 21 or later. |
| **MySQL Server and Workbench** | Workbench can open a connection to your local MySQL Server. HallSync was tested on MySQL Community Server 8.0.46. |

Install any missing tools using Steps 1–3. If all three checks pass, go straight to [Step 4](#step-4-download-and-extract-hallsync). Swing is included in the JDK. Maven downloads the HallSync libraries on the first build, so keep your internet connection on until the build finishes.

### Step 1: Install Java JDK

1. Open the [official Eclipse Temurin downloads](https://adoptium.net/temurin/releases/?version=21&os=windows&arch=x64&package=jdk).
2. Choose **JDK 21 → Windows → x64 → MSI** for a typical Intel/AMD Windows laptop. Download the JDK, rather than only a Java runtime.
3. Open the installer. Keep **Add to PATH** enabled and select the option to set **JAVA_HOME**, then finish the installation. The [official Windows installation guide](https://adoptium.net/installation/windows/) shows these options.
4. Open a **new Command Prompt** and run the following commands, one at a time:

```cmd
java -version
javac -version
```

Both should show a version number. The project requires JDK 21 or later; Java 21 and 26 are checked in CI. If your existing JDK 26 works, you can use it.

### Step 2: Install Apache Maven

1. Open the [official Maven downloads](https://maven.apache.org/download.cgi) and download a stable **Maven 3 Binary zip archive**. Choose the binary ZIP rather than the source ZIP.
2. Right-click the ZIP → **Extract All**. Move the extracted Maven folder to a permanent location, such as `C:\Tools`.
3. Open that Maven folder, then open **bin**. Check that it contains `mvn.cmd`. Copy the full folder address from File Explorer. For example, it might be `C:\Tools\apache-maven-3.10.0\bin`; use the actual version you downloaded.
4. In Windows Search, open **Edit environment variables for your account**. Under **User variables**, select **Path → Edit → New**, paste that bin-folder address, then click **OK** on the open dialogs.
5. Close Command Prompt, open a new one and run:

```cmd
mvn -version
```

You should see the Maven version and the JDK it uses. If Windows says Maven is not recognized, check that the Path entry points to the folder containing `mvn.cmd`, then open a new Command Prompt. See the [official Maven Windows guide](https://maven.apache.org/guides/getting-started/windows-prerequisites.html).

If Maven shows an older Java version, set `JAVA_HOME` to the JDK 21 or later installation folder in **Edit environment variables for your account**. Check that this folder contains `bin\javac.exe`, then open a new Command Prompt and run `mvn -version` again.

### Step 3: Install MySQL Server and Workbench

**MySQL Server stores the data. MySQL Workbench is the program you use to run the SQL setup. Install both.**

1. Download and open the [official MySQL Installer for Windows](https://dev.mysql.com/downloads/installer/). Use MySQL Server **8.0.46**, the version used by this project.
2. Choose **Custom** and select **MySQL Server 8.0.46** and **MySQL Workbench**. Follow the installer prompts and install any prerequisites it requests.
3. During server configuration, keep TCP/IP enabled and the port at **3306**, unless that port is already used. Choose and privately save your MySQL **root password**. This is your **MySQL administrator password**.
4. Configure MySQL to run as a Windows service and start automatically. Complete the installer.
5. Open Workbench. Open the local connection created by the installer. If none appears, click **+** beside **MySQL Connections**, enter host `127.0.0.1`, port `3306` and username `root`, then click **Test Connection** and enter the root password you chose.
6. Open that working connection. You will use it to execute the HallSync SQL file in Step 5.

If you already use MySQL and Workbench successfully, keep that installation and your existing administrator password. Workbench can be closed after setup; the MySQL Server service must remain running.

### Step 4: Download and extract HallSync

1. Open the [HallSync Java Swing desktop edition](https://github.com/mohamedrizee2005-ship-it/HallSync-Lecture-Hall-Booking-System/tree/main). Check that the branch selector shows **main**.
2. Click **Code → Download ZIP**, or use [Download the latest ZIP](https://github.com/mohamedrizee2005-ship-it/HallSync-Lecture-Hall-Booking-System/archive/refs/heads/main.zip).
3. Right-click the downloaded ZIP → **Extract All**. Use a short folder such as `C:\Users\HP\HS` (replace `HP` with your Windows username). If Windows shows `0x80010135: Path too long`, click **Cancel** and extract the original ZIP again to that short folder.
4. Open the extracted folder until you can see **`run_hallsync.cmd`**, **`application`** and **`database`** together. This is the project root. Run HallSync from here, rather than from inside the ZIP.

Downloading the ZIP gives you the project files. Step 5 creates the database on your own MySQL Server; it does not download someone else's accounts or bookings.

### Step 5: Create the database with the one SQL file

1. For a fresh HallSync installation, open your **MySQL administrator connection** in Workbench. If you already have a working `hallsync_db` and HallSync account on this laptop, follow the [update instructions](#update-an-existing-installation).
2. Choose **File → Open SQL Script** and open **`database/HallSync_Setup.sql`** from the extracted HallSync folder.
3. Enable **Stop Script Execution On Errors** in the SQL editor toolbar. Clear any text selection, then press **Ctrl + Shift + Enter** to run the whole script.
4. Check the **Action Output** panel. If execution stops with an error, fix that first. Successful completion returns a result saying **HallSync 3.0 ready**.
5. When the script creates the `hallsync_app` account for the first time, Workbench also shows its **generated password** in a result grid. Open that result tab and privately copy the exact cell under **generated password**. If you see only the final ready message or GRANT output, [generate a replacement in a new SQL tab](#the-generated-connection-password-is-missing-or-lost). If you already used that command successfully, use its most recent result.
6. Refresh the **Schemas** panel. You should see **`hallsync_db`**.

This single file creates the tables, rules, procedures, reference data and application connection account. It also supports upgrades of compatible existing HallSync installations. Keep the supplied SQL file; you do not need to create a separate file for every table or query. Saving an SQL file alone does not execute it.

### Step 6: Run HallSync and save its database connection

1. In the extracted project root, double-click **`run_hallsync.cmd`**.
2. Keep internet access available while Maven builds the application and downloads any required libraries. Wait for the HallSync desktop window to open, and keep the console window open while using HallSync.
3. On **Connect to MySQL**, paste the generated password into **Connection password**. The local address and username are prefilled. Expand **Database address and username** to check or edit them.

| Connection field | What to enter |
| --- | --- |
| Database address | `jdbc:mysql://127.0.0.1:3306/hallsync_db` |
| Connection username | `hallsync_app` |
| Connection password | The private generated password from Step 5 |

4. Click **Test & connect**. HallSync checks the connection and automatically creates **`application/db.local.properties`** on your laptop. The sign-in page then appears.

Use the MySQL host and port from Step 3 if you chose different ones. The connection form uses `hallsync_app`; the root credentials are used only for privileged setup in Workbench and Step 7.

**Keep `db.local.properties` private and keep a backup.** It saves your connection settings for later runs and updates. It is not included in the GitHub ZIP and must never be uploaded to GitHub.

If the desktop window does not open, open Command Prompt in the extracted project root and run this command. Read the first build or startup error in the console.

```cmd
run_hallsync.cmd --console
```

### Step 7: Create the first HallSync administrator

1. On the sign-in page, expand **Local installation setup → Create administrator**.
2. Enter your **MySQL admin username** (usually `root`) and the **MySQL admin password** you chose during MySQL installation. These credentials authorize this one-time setup and are not saved by the form.
3. Enter the administrator's name, email and a HallSync username, such as `project_admin`. Choose a separate **HallSync sign-in password** of 8–128 characters and confirm it.
4. Click **Create administrator**. Return to sign-in and use the HallSync username and password you just chose.

The generated `hallsync_app` password connects Java to MySQL. Your new `project_admin` password signs you into HallSync. They serve different purposes; see the [password table](#connection-help) if you are unsure.

If this database already has a working HallSync administrator, sign in with that account instead of creating another one.

### Step 8: Check all three roles

1. **Register.** On the sign-in screen, choose **Create a student account** and **Register as a lecturer** to create separate accounts. Use test details on a private demonstration installation. The lecturer form requires a department and staff ID.
2. **Approve the accounts.** Sign in as administrator. Open **Account approvals**, select a Pending registration and click **Review application → Approve**. Confirm the identity verification checkbox, then click **Approve** to finish. Repeat for the other registration.
3. **Request a hall.** Sign in as the lecturer. Open **Find a hall**, choose a future date, enter start and end times and attendance, then click **Check availability → Book this space**. For a quick demonstration select the **Event** session type, enter a purpose, review the details and click **Send request**. The request appears as **Pending** in **My bookings**.
4. **Approve the booking.** Sign in as administrator. Open **Booking approvals**, select the Pending booking, click **Booking details → Approve**, then confirm.
5. **Check the timetable.** Sign in as the student. Open **Schedule**, choose the booking date and check that the approved session appears. Try the same time in **Find a hall** to see that the booked hall is unavailable for that interval.

For a Lecture or Tutorial, first add a **Course unit** and **Student group** in **Campus manager** so the lecturer can select them in the request. Use **Buildings → Add building** and **Lecture halls → Add lecture hall** to extend the catalogue. Review the supplied room capacities and equipment, and enter existing timetable reservations before relying on availability.

See [Three roles](#three-roles) and [Request a hall as a lecturer](#request-a-hall-as-a-lecturer) below for the normal workflows.

For later daily use, keep MySQL running, open **`run_hallsync.cmd`** and sign in. Your saved connection settings are reused.

## Run on macOS

1. Open **Terminal**, then run `java -version`, `javac -version` and `mvn -version`. You need JDK 21 or later and Maven 3. Check the Java version Maven reports.
2. If the JDK is missing, open **Apple menu → About This Mac** to check the processor. Install the Temurin **JDK 21 macOS PKG** for **AArch64** on Apple Silicon or **x64** on Intel. [Eclipse Temurin downloads](https://adoptium.net/temurin/releases/?version=21&os=mac&package=jdk)
3. If Maven is missing, download the Maven 3 **Binary tar.gz** archive. Extract it and move the extracted directory into your home folder. Rename that directory to `apache-maven` and check that it contains `bin/mvn`. Run these commands in Terminal, then verify the Maven and Java versions. [Apache Maven download](https://maven.apache.org/download.cgi)

   ```sh
   export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
   export PATH="$JAVA_HOME/bin:$HOME/apache-maven/bin:$PATH"
   mvn -version
   ```

   The first command selects the JDK 21 from Step 2. If you already use a newer JDK, such as 26, use its version in place of `21`. To keep these settings for new Terminal windows, add the two `export` lines to `~/.zshrc` if you use the default zsh shell.

4. Open Workbench and confirm your local MySQL connection works. If you need MySQL Server, choose the **8.0.46** macOS package for your Mac and macOS version. In the installer, choose and save your MySQL administrator password privately, then start MySQL Server. Download Workbench separately if needed. [MySQL Server 8.0](https://dev.mysql.com/downloads/mysql/8.0.html) · [MySQL macOS installation](https://dev.mysql.com/doc/refman/8.0/en/macos-installation-pkg.html) · [MySQL Workbench download](https://dev.mysql.com/downloads/workbench/)
5. Download the [HallSync ZIP from `main`](https://github.com/mohamedrizee2005-ship-it/HallSync-Lecture-Hall-Booking-System/archive/refs/heads/main.zip), double-click it in Finder to extract it, and find the folder containing `run_hallsync.command`.
6. On a fresh database, open `database/HallSync_Setup.sql` in Workbench as your MySQL administrator. Clear any text selection and use **Execute the selected portion of the script or everything if there is no selection** on the SQL toolbar. Check **Action Output** and save the generated `hallsync_app` password privately. See [Step 5](#step-5-create-the-database-with-the-one-sql-file) for the expected result. If you already use HallSync on this Mac, follow the [update instructions](#update-an-existing-installation) and copy your saved connection settings into the new folder. [MySQL Workbench SQL toolbar](https://dev.mysql.com/doc/workbench/en/wb-sql-editor-toolbar.html)
7. In Terminal, type `cd ` with a trailing space, drag the extracted HallSync folder from Finder into Terminal and press Enter. Run:

   ```sh
   sh run_hallsync.command
   ```

8. When the Swing window opens, enter your generated password on **Connect to MySQL**. Then [create your first HallSync administrator](#step-7-create-the-first-hallsync-administrator) or sign in with your existing HallSync account. Keep Terminal open while HallSync runs.

## Update an existing installation

Use this section when HallSync already works on your laptop and a newer version is available in GitHub. Reuse your installed tools, MySQL database and HallSync sign-in account.

**Updating from a version with Forgot password?** The Swing appearance update uses the same database. Keep your private connection settings and follow the normal update steps below.

**Updating from a version without password recovery?** Before launching the new ZIP, back up your database and run `database/HallSync_Setup.sql` once in Workbench. This adds the recovery table and procedure to your existing database. Follow [When an update changes the database](#when-an-update-changes-the-database).

### Normal update — keep your local settings

1. **Stop the old HallSync application.** Close its console window, or press **Ctrl + C** in that window. Keep MySQL Server running.
2. **Save your private settings.** Copy **`application/db.local.properties`** out of the old project folder to a safe private location before replacing or deleting that folder.
3. **Download the new version.** Use **Code → Download ZIP** or [Download the latest ZIP](https://github.com/mohamedrizee2005-ship-it/HallSync-Lecture-Hall-Booking-System/archive/refs/heads/main.zip). Extract it into a **new folder**.
4. **Copy the one settings file.** Paste your saved **`db.local.properties`** into the new version's **`application`** folder. Keep that exact filename.
5. **Check whether the database setup changed.** For a Java/interface-only update, continue to Step 6. If `database/HallSync_Setup.sql` changed, follow [When an update changes the database](#when-an-update-changes-the-database) first. The GitHub commit's changed-file list shows which files changed.
6. **Start the new version.** On Windows, double-click **`run_hallsync.cmd`**. On macOS, open Terminal in the new project folder and run **`sh run_hallsync.command`**. It rebuilds the application from the updated code automatically; let the build finish.
7. **Sign in and check your data.** Your existing accounts and bookings should appear from the same database. Keep the old folder and backups until you confirm the new version works.

The saved file should be in this location:

**New project folder → `application` → `db.local.properties`**

For a normal code update on the same laptop, the private settings file is the only old project file you need to copy. Maven builds a new `target` folder from the new code. Your actual accounts and bookings stay in **MySQL Server**, not in the extracted project folder. Copying `db.local.properties` preserves the connection; it is not a database backup.

An update to **README.md only** changes the instructions. You can read the new instructions on GitHub without reinstalling the application.

### When an update changes the database

1. Stop HallSync. In Workbench, open your MySQL administrator connection and use **Server → Data Export**. Select **`hallsync_db`**, choose **Dump Structure and Data**, export it to a private **Self-Contained File**, and wait for the export to finish. Include stored procedures/functions if that export option is available.
2. Open the **new version's** **`database/HallSync_Setup.sql`**. Enable **Stop Script Execution On Errors**, then execute the whole file with **Ctrl + Shift + Enter**.
3. Check for errors before starting HallSync. Supported repeat runs retain existing accounts, password hashes, IDs, bookings and decisions. The existing `hallsync_app` connection password is preserved, so keep using your copied settings file.
4. Start the new launcher and sign in with your existing HallSync account.

**Keep the existing `hallsync_db` database.** Dropping it would remove your saved records. If the setup reports an incompatible schema, keep the backup and resolve the error before continuing.

### If you deleted the old project folder

If MySQL still has `hallsync_db`, your records may still be there. Extract the new ZIP and run it. If you have a private backup of `db.local.properties`, put it in `application` first. Otherwise, use the connection form with your existing `hallsync_app` password. If that password is lost, follow [Connection help](#connection-help). Sign in with your existing HallSync account after reconnecting.

A different laptop normally has a different MySQL Server. Follow [First-time setup](#first-time-setup-windows) there and use that laptop's own connection credentials. Sharing the repository link shares the code; it does not create a shared live database.

## Recover a HallSync account

You can reset the password for an active **Student**, **Lecturer** or **Administrator** account. You need a one-time code from the operator of your HallSync MySQL database.

### Get a recovery code

1. Contact your HallSync administrator. They verify your identity, then ask the local database operator to issue the code. For your own administrator account on a local installation, use the MySQL administrator credentials you use in Workbench.
2. The operator opens **Forgot password? → Local database operator → Issue a recovery code** on the HallSync sign-in screen.
3. The operator enters your **HallSync username** and their own **MySQL administrator credentials**, confirms the identity check, then selects **Generate code**.
4. The operator shares the code privately with you. Copy it from the window before closing it. The code expires in **15 minutes**. Issuing a new code invalidates the previous one.

### Choose a new password

1. On the HallSync sign-in screen, click **Forgot password?**.
2. Enter your **HallSync username**, the **recovery code** and a new password of 8–128 characters. Repeat the password and select **Reset password**.
3. Sign in with the new password. The code is consumed and previously signed-in sessions must sign in again when they next access the database.

Recovery updates the password for the same account. Your role, bookings and history stay with that account. Pending registrations still require approval. For a lost MySQL connection password, use the separate Workbench steps below.

[View the recovery screen and department dropdown in both themes](.github/assets/hallsync-recovery.webp).

## Connection help

### Which password do I use?

| Password | Where it comes from | Where you use it |
| --- | --- | --- |
| **MySQL administrator password** | You chose it when installing/configuring MySQL, usually for `root` | Workbench administrator connection and the one-time **Create administrator** form |
| **MySQL connection password** | The SQL setup generates it for `hallsync_app` | HallSync **Test & connect**; saved privately in `application/db.local.properties` |
| **HallSync sign-in password** | You choose it when creating or registering a HallSync account | HallSync sign-in page with your application username |

There is no shared default administrator password in the downloaded project.

### The generated connection password is missing or lost

For an existing `hallsync_app` account, rerunning setup keeps its password and does not generate a new one. Reuse your existing private settings if you have them.

If the full setup succeeded and you missed the password grid, use this procedure on the same server.

1. Close HallSync. Open your local Workbench connection as `root` and enter your MySQL root password.
2. Press **Ctrl + T** to open a new SQL tab. Paste the statement below. With the cursor inside it, press **Ctrl + Enter** once. Each successful execution generates a different password.

```sql
ALTER USER 'hallsync_app'@'127.0.0.1'
IDENTIFIED BY RANDOM PASSWORD;
```

3. In **Result Grid**, find the row for `hallsync_app` and copy the exact cell under **generated password**. Keep it private. If you already completed this step and saved the result, continue with that password.
4. In the fresh ZIP, double-click **run_hallsync.cmd**. If using an older folder that already has `application/db.local.properties`, first move that file to a private backup location. On **Connect to MySQL**, enter the new **Connection password** and click **Test & connect**. HallSync saves the working settings.

[MySQL reference for generated passwords](https://dev.mysql.com/doc/refman/8.0/en/password-management.html#random-password-generation)

This changes only the database connection password. Your HallSync sign-in passwords and saved bookings stay the same. Any other HallSync instance using this MySQL account must also use the new connection password.

### Common startup problems

| What you see | What to do |
| --- | --- |
| `java` or `javac` is not recognized | Finish [Step 1](#step-1-install-java-jdk), check the JDK PATH setting and open a new Command Prompt. |
| `mvn` is not recognized | Repeat the bin-folder PATH check in [Step 2](#step-2-install-apache-maven). |
| The launcher disappears or shows an error | Open Command Prompt in the extracted project root and run `run_hallsync.cmd --console`. Read the error that stays on screen. |
| The build cannot download libraries | Check your internet connection and run the launcher again. |
| Saved database settings cannot connect | Start the MySQL Server service and restart HallSync. Check that the saved host, port and connection password match that MySQL Server. If the settings changed, move the private settings file aside and reconnect through the form. |
| The database username or password is not accepted | Use `hallsync_app` and its generated connection password on the connection page. Check the password table above; use the reset steps only if that connection password is lost. |
| The desktop window does not open | Run `run_hallsync.cmd --console` from the extracted project folder. Check that both `java -version` and `mvn -version` report the intended JDK. |
| Windows shows `0x80010135: Path too long` | Cancel and extract the ZIP again to a short folder. See [Step 4](#step-4-download-and-extract-hallsync). |
| MySQL Workbench connects, but HallSync says the database is missing | Check that the JDBC address points to the same server and port as Workbench. For a new database, finish the full SQL script in [Step 5](#step-5-create-the-database-with-the-one-sql-file). |
| A new student or lecturer cannot sign in | Check that an administrator approved the application under **Account approvals**. Then use the HallSync username and password chosen during registration. |
| GitHub still shows an older language percentage | Download **Code → Download ZIP** from `main`. The current package contains the Java Swing application, Java tests and SQL installer. GitHub updates the language bar separately. |

Never upload passwords, `db.local.properties` or private database backups to GitHub.

For a connection diagnostic after the first build, open Command Prompt or Terminal in the project's `application` folder and run:

```sh
java -cp target/hallsync.jar lk.ac.kln.hallsync.ConnectionCheck
```

The check reads the saved settings and reports the database name, MySQL version, active database role and TLS status. It prints **Connection check succeeded.** when it can also read the department catalogue.

## Three roles

| Role | Registration and approval | Main actions |
| --- | --- | --- |
| Student | Public registration → inactive → administrator verifies university identity → approved | View active halls and published schedules, filter courses, export calendar, submit and track own room reports |
| Lecturer | Public registration with staff ID → inactive → administrator verifies identity → approved | Student viewing actions plus request halls, manage own Pending requests, cancel own reservations, view own agenda/calendar |
| Administrator | Local privileged initialization or provisioning by an existing administrator | Manage halls and access, approve registrations and bookings, maintain equipment, create closures, resolve room reports, view dated reports and exports |

Registration and booking approval are separate. Public signup cannot create an administrator. A matching name, staff ID or email is not proof of ownership: the administrator checks university records and confirms the registration through an independent university channel. This is manual verification, not university single sign-on or automatic email verification. Reviewers never receive passwords. Passwords use salted Argon2id hashes and require 8–128 characters.

Existing administrator-provisioned users remain valid. New student and lecturer self-registrations require approval. Rejection requires a reason and keeps the account inactive. A decision and account activation commit together, with reviewer, time and note retained. Rejected applications cannot be replayed into Approved. Contact the administrator for registration corrections or for [password recovery](#recover-a-hallsync-account).

Administrators can change other accounts' roles or active state in **People → Manage**. They cannot change their own access, activate an unverified applicant through that shortcut, or remove the final active administrator. The desktop rechecks the current role and active state, so old session privileges do not survive a role change.

## Request a hall as a lecturer

1. Choose **Register as a lecturer** and submit your name, email, username, department, staff ID and password. Wait for approval in **Account approvals**.
2. Sign in and open **Find a hall**. Choose a future date, start/end time and attendance. Filter by building, faculty or working equipment. Published capacities are included; equipment filters use locally recorded working quantities.
3. Click **Check availability**. Results marked **Available** match the checked time and attendance. Choose **Book this space** on a result, or open **View space → Book this space**. Complete your purpose and session type. Lectures and tutorials require a course unit and at least one student group; an administrator adds these through Campus manager.
4. Choose any required student groups using the checkboxes. Use **Continue** to review your details, then click **Send request**. It starts **Pending** and reserves no room. A different administrator approves it through **Booking approvals** after the database rechecks capacity, conflicts and closures.
5. View progress in **My bookings**. Only Pending requests can be edited. To move an Approved session, cancel it and create a new request.

Students have no booking or administration controls. Their timetable is the published campus schedule with a course filter; it does not claim to know enrollment. Lecturers can switch to **My approved bookings** and export an ICS calendar. Import the downloaded ICS into Google Calendar, Outlook or another calendar application; it is a snapshot, not a live synchronization feed. **Course materials** links to the university learning portal.

## Campus data and sources

The university directory includes seven faculty references and 57 department names. Faculty names identify directory entries and locations; the application's institutional brand is **University of Kelaniya** throughout.

The setup seeds **14 Active teaching rooms with published capacities**, including all three listed F4 rooms (201: 350; 102: 100; 101: 80 seats) and selected K14, K1, K2, K27 and K28 rooms. Capacities come from the [official university classroom directory](https://cbs.kln.ac.lk/classrooms), checked on 12 November 2026. The directory is a published reference, not a live reservation feed or a guarantee of current seating. Existing matching halls are never overwritten or automatically reactivated by a repeat setup/import.

A8 Auditorium's **sixth-floor** location is sourced from the [university's 2023 SDG archive](https://sdgpt.kln.ac.lk/archives/2023). Its capacity remains unconfirmed, so it is a setup suggestion rather than an automatically bookable hall. Room codes such as `201` do not prove a floor level. Other unpublished floors remain empty; administrators can enter confirmed values in **Campus manager → Lecture halls → Manage**.

The equipment type catalogue includes projection, audio and connectivity, supported by the [university's teaching-facility description](https://fct.kln.ac.lk/facility/lecture-rooms). Per-room equipment counts and working quantities are not published there, so they are entered after local inspection. HallSync does not fabricate smart boards, AC units or working inventories. **Hall care** manages quantities; **Room reports** lets students and lecturers flag discrepancies and administrators record resolutions.

Source URLs and reference dates are included in `application/src/main/resources/campus.json` and linked from hall details. Campus photography is bundled locally and credited in [PHOTO_CREDITS.md](PHOTO_CREDITS.md). It depicts campus buildings and grounds, not the interior of every listed room.

## Booking integrity

- Times use Asia/Colombo. Start must be before end, the start must be in the future, purpose must be nonblank and attendance must be a positive integer within capacity.
- **Active** describes an operational hall. **Available for your time** is calculated for the chosen interval; a booking never permanently switches a hall's operational state.
- Overlap uses `existing_start < requested_end AND existing_end > requested_start`. Adjacent sessions are allowed. Pending requests may compete; only one conflicting request can be approved.
- Approval and maintenance use the same hall-row lock and coordinated transaction. Two simultaneous administrators cannot approve conflicting reservations. A closure cannot silently displace an approved booking.
- The requester comes from the authenticated session and owns the booking. An administrator cannot approve their own hall request.
- Cancelled, Rejected and Completed bookings remain terminal and are retained with history. Completed is allowed only after an Approved session ends.
- Hall edits cannot invalidate future approved reservations. Retiring a hall with history makes it Inactive; an unused hall can be removed. Quantity must be positive and `0 <= WorkingQuantity <= Quantity`.
- Students and lecturers see only their own discrepancy reports; administrators see the queue. Resolution requires an administrator and a note.

## Reports and operation

**Reports** includes inclusive date-range filtering (up to 367 days), booking status distribution, scheduled hall hours, detailed tables and CSV download. **Print / PDF** opens the system print dialog. Choose your OS PDF printer if it is available. Equipment inventory is current and is explicitly labelled independently of the booking date filter. Scheduled hours measure reservation duration, not actual room occupancy.

Overview and both approval screens refresh once a minute while the application is focused and idle. Submission and approval always validate against the current database. A manual Refresh action is available. Automatic report delivery, recurring bookings, automatic timetable generation, enrollment tracking and assignment management are excluded to keep this a focused booking system. Reports are exported on demand; no email is sent automatically.

The desktop UI calls the existing Java application services through a background worker. It checks the signed-in account against the current database before loading data or making changes. The JDBC connection uses TLS and the restricted `hallsync_app` account.

## Code layout and verification

| Location | Purpose |
| --- | --- |
| `database/HallSync_Setup.sql` | Single repeatable schema, upgrades, procedures, UOK seed and connection-login setup |
| `application/src/main/java/lk/ac/kln/hallsync/model` | Domain records and status/type enums |
| `application/src/main/java/lk/ac/kln/hallsync/auth` | Password hashing, authentication and privileged initialization |
| `application/src/main/java/lk/ac/kln/hallsync/service` | Role rules, validation, booking, reports, calendar and room-report operations |
| `application/src/main/java/lk/ac/kln/hallsync/repository` | Repository interfaces and JDBC implementations with bound parameters |
| `application/src/main/java/lk/ac/kln/hallsync/desktop` | Java Swing windows, forms, charts, themes and workflow screens |
| `application/src/main/resources/images` | Licensed University of Kelaniya campus photographs |
| `application/src/test/java` | Java/JDBC/API regression checks and Swing window checks on disposable schemas |
| `application/src/test/java/lk/ac/kln/hallsync/StoredRuleCheck.java` | Constraints, privilege boundaries, transactions and concurrent approval checks |

MySQL is the supported database. Existing normalized names are retained: `USER_ACCOUNT`, `DEPARTMENT`, `BUILDING`, `LECTURE_HALL`, `FACILITY`, `HALL_FACILITY`, `COURSE_UNIT`, `STUDENT_GROUP`, `BOOKING`, `BOOKING_GROUP`, `HALL_BLOCK`, `ACCOUNT_APPLICATION`, `ROOM_ISSUE` and `ACCOUNT_RECOVERY`. The older lecturer application table is renamed safely during upgrade. A shared booking/timetable model avoids storing the same reservation in two conflicting `bookings` and `schedules` tables. The database has 14 tables, 85 columns, 20 foreign keys, 35 CHECK constraints, four reporting views and 38 procedures.

VS Code: open the extracted root and select **HallSync: Desktop application**. NetBeans: open the `application` Maven project. To build and run manually:

```cmd
cd application
mvn clean package
java -jar target/hallsync.jar
```

The desktop uses standard Swing with Java2D styling. System printing uses the native dialog and the fonts available on the computer. The migration preserves the campus photography, palette, sign-in split layout, navigation and workflows using native controls.

### Run the integration checks

Use a disposable MySQL 8.0.46 test instance and an active desktop display. From the repository root, build the project and run the Java test entry point. Set `HALLSYNC_RUN_INTEGRATION_TESTS=1` first. If needed, set `HALLSYNC_TEST_HOST`, `HALLSYNC_TEST_PORT`, `HALLSYNC_TEST_USER` and `HALLSYNC_TEST_PASSWORD` for the test instance. The runner creates uniquely named schemas, roles and synthetic accounts and drops those objects after testing.

```sh
mvn -f application/pom.xml clean package
java -cp application/target/test-classes:application/target/hallsync.jar lk.ac.kln.hallsync.DatabaseIntegration
```

Use a semicolon as the Windows classpath separator. The Swing tests save screenshots under `application/target`. The included photography is already packaged. To verify or restore it, run `java -cp application/target/hallsync.jar application/tools/RestoreCampusPhotos.java` from the repository root.

Native window chrome, calendar controls, scrollbars and the print dialog follow each operating system. Segoe UI and Georgia are used where available, with installed fallback fonts elsewhere.
