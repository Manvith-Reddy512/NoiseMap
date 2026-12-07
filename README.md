# NoiseMap 🎙️🗺️

### Crowdsourced Urban Noise Pollution Monitoring System

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android)
![Language](https://img.shields.io/badge/Language-Java-orange)
![Backend](https://img.shields.io/badge/Backend-AWS-FF9900?logo=amazonwebservices)
![Database](https://img.shields.io/badge/Database-DynamoDB-4053D6)
![Maps](https://img.shields.io/badge/Maps-Google%20Maps-4285F4?logo=googlemaps)
![Min SDK](https://img.shields.io/badge/Min%20SDK-26-green)
![Target SDK](https://img.shields.io/badge/Target%20SDK-36-blue)

## Overview

**NoiseMap** is a cloud-integrated Android application designed to monitor, analyse and visualise environmental noise pollution through crowdsourced data collection.

The application transforms smartphones into portable noise monitoring devices by utilising their built-in microphones and GPS capabilities. Users can measure ambient noise levels, associate recordings with geographical locations, and contribute to a shared, interactive noise pollution heatmap.

By combining mobile sensing, cloud computing, geographical visualisation and crowdsourcing, NoiseMap provides an accessible and scalable approach to understanding urban noise pollution without requiring specialised monitoring equipment.

---

## Table of Contents

- [Objectives](#objectives)
- [Key Features](#key-features)
- [Application Screenshots](#application-screenshots)
- [System Architecture](#system-architecture)
- [How It Works](#how-it-works)
- [Technology Stack](#technology-stack)
- [Project Structure](#project-structure)
- [Prerequisites](#prerequisites)
- [Cloud Infrastructure Setup](#cloud-infrastructure-setup)
- [Project Configuration](#project-configuration)
- [Build and Run](#build-and-run)
- [API Endpoints](#api-endpoints)
- [Application Permissions](#application-permissions)
- [Limitations](#limitations)
- [Future Enhancements](#future-enhancements)

---

## Objectives

- Develop an accessible smartphone-based environmental noise monitoring system.
- Enable crowdsourced noise data collection across urban areas.
- Visualise geographical noise pollution patterns through an interactive heatmap.
- Provide users with personalised noise recording history and analytics.
- Implement a scalable, serverless cloud backend using AWS.
- Support offline data collection with automatic cloud synchronisation.
- Promote awareness of environmental noise pollution.

---

## Key Features

| Feature | Description |
|---|---|
| Noise Measurement | Measures ambient noise using the smartphone's built-in microphone and RMS-based decibel estimation. |
| Microphone Calibration | Establishes a device-specific microphone noise floor through a five-second calibration process. |
| GPS Geotagging | Associates each noise reading with geographical coordinates and a corresponding place name. |
| Interactive Heatmap | Visualises crowdsourced noise readings using colour-coded hexagonal overlays on Google Maps. |
| Offline-First Storage | Stores recordings locally using SQLite, allowing data collection without internet connectivity. |
| Automatic Cloud Synchronisation | Uploads locally stored readings to AWS DynamoDB when network connectivity becomes available. |
| User Authentication | Supports account registration, email verification, login and logout through AWS Cognito. |
| Guest Mode | Allows unauthenticated users to explore the noise heatmap without contributing recordings. |
| Recording History | Provides authenticated users with access to their previous noise measurements. |
| Analytics Dashboard | Displays recording statistics and noise source distributions using graphical charts. |
| Background Recording | Supports periodic noise sampling through an Android foreground service. |
| CSV Export | Allows users to export their recorded noise data for external analysis. |
| Noise Alerts | Notifies users when recorded noise exceeds a configured threshold. |
| Personalised Settings | Maintains individual calibration values, preferences and recording history for each user. |
| Wi-Fi-Only Synchronisation | Allows users to restrict cloud synchronisation to Wi-Fi connections. |

---

## Application Screenshots

### Authentication and Onboarding

<p align="center">
  <img src="assets/Splash_Page.jpeg" width="28%" alt="Splash Screen" />
  &nbsp;
  <img src="assets/Login.jpeg" width="28%" alt="Login Screen" />
  &nbsp;
  <img src="assets/SignUp.jpeg" width="28%" alt="Sign Up Screen" />
</p>

<p align="center">
  <b>Splash Screen &nbsp; | &nbsp; Login &nbsp; | &nbsp; Sign Up</b>
</p>

### User Verification and Dashboards

<p align="center">
  <img src="assets/OTP.jpeg" width="28%" alt="OTP Verification" />
  &nbsp;
  <img src="assets/Guest_Dashboard.jpeg" width="28%" alt="Guest Dashboard" />
  &nbsp;
  <img src="assets/User_Dashboard.jpeg" width="28%" alt="User Dashboard" />
</p>

<p align="center">
  <b>OTP Verification &nbsp; | &nbsp; Guest Dashboard &nbsp; | &nbsp; User Dashboard</b>
</p>

### Noise Monitoring and Visualisation

<p align="center">
  <img src="assets/Calibration.jpeg" width="28%" alt="Microphone Calibration" />
  &nbsp;
  <img src="assets/Recording.jpeg" width="28%" alt="Noise Recording" />
  &nbsp;
  <img src="assets/Heatmap.jpeg" width="28%" alt="Noise Pollution Heatmap" />
</p>

<p align="center">
  <b>Calibration &nbsp; | &nbsp; Noise Recording &nbsp; | &nbsp; Heatmap</b>
</p>

### History, Analytics and Profile

<p align="center">
  <img src="assets/Readings.jpeg" width="28%" alt="Recording History" />
  &nbsp;
  <img src="assets/Analytics.jpeg" width="28%" alt="Analytics Dashboard" />
  &nbsp;
  <img src="assets/User_Profile.jpeg" width="28%" alt="User Profile" />
</p>

<p align="center">
  <b>Recording History &nbsp; | &nbsp; Analytics &nbsp; | &nbsp; User Profile</b>
</p>

---

## System Architecture

NoiseMap follows an offline-first, cloud-integrated architecture that separates mobile data acquisition, local storage, cloud processing, authentication and geographical visualisation.

```mermaid
flowchart TD
    U[User] --> A[NoiseMap Android Application]

    A --> AUTH[AWS Cognito]
    AUTH --> ACCOUNT[Authentication and Verification]

    A --> MIC[Smartphone Microphone]
    A --> GPS[Fused Location Provider]

    MIC --> RMS[RMS Calculation and dB Estimation]
    GPS --> GEO[Coordinates and Place Name]

    RMS --> DB[(Local SQLite Database)]
    GEO --> DB

    DB --> SYNC[Sync Manager]
    SYNC --> API[Amazon API Gateway]

    API --> SAVE[AWS Lambda - Save Readings]
    SAVE --> DDB[(Amazon DynamoDB)]

    DDB --> GET[AWS Lambda - Retrieve Readings]
    GET --> API

    API --> CLIENT[Cloud Readings Client]
    CLIENT --> HEX[Hexagonal Spatial Aggregation]
    HEX --> MAP[Google Maps Heatmap]

    DB --> ANALYTICS[Analytics Dashboard]
    DB --> HISTORY[Recording History]
    DB --> CSV[CSV Export]

    MAP --> A
    ANALYTICS --> A
    HISTORY --> A
```

### Architecture Components

| Layer | Components | Responsibility |
|---|---|---|
| Presentation Layer | Java, XML, Material3 | User interface and application navigation |
| Sensor Layer | AudioRecord, GPS | Audio sampling and location acquisition |
| Processing Layer | RMS Calculation, Calibration | Noise measurement and signal processing |
| Local Storage Layer | SQLite | Offline recording storage and retrieval |
| Synchronisation Layer | SyncManager | Uploading unsynchronised readings |
| API Layer | Amazon API Gateway | Communication between the application and cloud backend |
| Compute Layer | AWS Lambda | Processing incoming and outgoing noise data |
| Cloud Storage Layer | Amazon DynamoDB | Persistent storage of crowdsourced readings |
| Authentication Layer | AWS Cognito | User registration, verification and authentication |
| Visualisation Layer | Google Maps SDK, MPAndroidChart | Heatmap rendering and graphical analytics |
| Security Layer | AWS IAM | Cloud resource access control |

---

## How It Works

### 1. User Authentication

Users can register or log in using AWS Cognito.

The authentication workflow includes:

- Account registration
- Email-based OTP verification
- User login
- Session management
- User logout

Guest users can access the shared heatmap, while authenticated users can record noise, contribute readings and access personal analytics.

### 2. Microphone Calibration

Before recording, the application performs a five-second calibration in a quiet environment.

The calibration process establishes a device-specific microphone noise floor, which is used as a reference for subsequent noise measurements.

Calibration values are stored separately for individual users.

### 3. Noise Measurement

The application captures audio using Android's `AudioRecord` API with the following configuration:

| Parameter | Value |
|---|---|
| Sampling Rate | 44,100 Hz |
| Audio Encoding | PCM 16-bit |
| Input Source | Smartphone Microphone |
| Processing Method | Root Mean Square (RMS) |
| Measurement | Relative Decibel Estimation |

The RMS amplitude of an audio buffer is calculated as:

$$
RMS = \sqrt{\frac{1}{N}\sum_{i=1}^{N}x_i^2}
$$

Where:

- `N` represents the number of audio samples.
- `x_i` represents the amplitude of an individual sample.

The general relationship between RMS amplitude and relative decibel level is:

$$
dB_{relative} = 20\log_{10}\left(\frac{RMS}{RMS_{reference}}\right)
$$

The resulting value represents an estimated noise level relative to a reference amplitude.

> Smartphone microphones are not calibrated sound level meters. The measurements are intended for indicative environmental monitoring rather than certified sound pressure level measurements.

### 4. Location Acquisition

The Fused Location Provider retrieves the geographical position of the device.

Each recording is associated with:

- Latitude
- Longitude
- Place name obtained through reverse geocoding
- Recording timestamp
- Noise measurement
- Noise source category

### 5. Local Data Storage

Noise recordings are initially stored in a local SQLite database.

This offline-first approach ensures that:

- Recordings can be collected without internet access.
- Network interruptions do not immediately result in data loss.
- Users can access their local recording history.
- Pending readings can be synchronised later.

### 6. Cloud Synchronisation

The synchronisation manager identifies locally stored readings that have not yet been uploaded.

When network connectivity is available, readings are transmitted through the following pipeline:

```text
SQLite Database
      |
      v
SyncManager
      |
      v
Amazon API Gateway
      |
      v
AWS Lambda
      |
      v
Amazon DynamoDB
```

Users can optionally enable Wi-Fi-only synchronisation.

### 7. Hexagonal Noise Heatmap

The application retrieves crowdsourced readings from DynamoDB through API Gateway and AWS Lambda.

Instead of displaying individual markers for every recording, the application aggregates readings into fixed geographical hexagonal regions.

Each hexagon represents the aggregated noise level of its corresponding geographical area.

| Colour | Noise Level |
|---|---|
| Green | Relatively quiet |
| Yellow | Moderate noise |
| Orange | High noise |
| Red | Very high noise |

The hexagons are rendered as polygon overlays using the Google Maps SDK.

This approach provides a cleaner geographical representation of noise pollution patterns across urban areas.

### 8. Background Recording

An optional Android foreground service periodically collects noise measurements at approximately ten-minute intervals.

The service displays a persistent notification while active and operates subject to Android microphone permissions, foreground service restrictions and device battery management policies.

### 9. Analytics and Data Export

The application provides authenticated users with:

- Personal recording history
- Noise source category distributions
- Graphical analytics
- CSV data export

Exported CSV files are stored in:

```text
Downloads/NoiseMap/
```

---

## Technology Stack

### Mobile Application

| Technology | Purpose |
|---|---|
| Java | Primary application development language |
| XML | Android user interface layouts |
| Android Studio | Development environment |
| Android SDK | Native Android application development |
| Material3 | Application styling and UI components |
| AudioRecord API | Real-time microphone audio acquisition |
| SQLite | Local database management |
| RecyclerView | Displaying recording history |
| DrawerLayout | Navigation and profile drawer |
| Android Foreground Services | Periodic background noise monitoring |
| MediaStore API | CSV file export |
| SharedPreferences | User preferences and calibration settings |

### Cloud Infrastructure

| AWS Service | Purpose |
|---|---|
| Amazon API Gateway | HTTPS REST-style API communication |
| AWS Lambda | Serverless backend processing |
| Amazon DynamoDB | Cloud-based NoSQL data storage |
| Amazon Cognito | User authentication and email verification |
| AWS IAM | Permissions and resource access management |
| Amazon CloudWatch | Lambda logging and backend monitoring |

### Maps and Visualisation

| Technology | Purpose |
|---|---|
| Google Maps SDK for Android | Interactive geographical visualisation |
| Fused Location Provider | Device location acquisition |
| Android Geocoder | Reverse geocoding |
| Google Maps Polygon API | Hexagonal heatmap rendering |
| MPAndroidChart | Statistical charts and analytics |

### Backend

| Technology | Purpose |
|---|---|
| Node.js | AWS Lambda runtime |
| JavaScript | Backend function implementation |
| AWS SDK | Communication with AWS resources |
| JSON | Data exchange between application and backend |
| HTTP API | Client-server communication |

---

## Project Structure

```text
NoiseMap/
│
├── app/
│   └── src/
│       └── main/
│           ├── java/com/example/mad_project/
│           │   │
│           │   ├── activities/
│           │   │   ├── SplashActivity.java
│           │   │   ├── LoginActivity.java
│           │   │   ├── SignUpActivity.java
│           │   │   ├── MainActivity.java
│           │   │   ├── RecordingActivity.java
│           │   │   ├── CalibrationActivity.java
│           │   │   ├── MapActivity.java
│           │   │   ├── HistoryActivity.java
│           │   │   └── AnalyticsActivity.java
│           │   │
│           │   ├── base/
│           │   │   └── BaseActivity.java
│           │   │
│           │   ├── helpers/
│           │   │   ├── AudioRecorderHelper.java
│           │   │   ├── LocationHelper.java
│           │   │   ├── HeatmapHelper.java
│           │   │   ├── ExportHelper.java
│           │   │   └── NotificationHelper.java
│           │   │
│           │   ├── cloud/
│           │   │   ├── CloudConfig.java
│           │   │   ├── SyncManager.java
│           │   │   └── CloudReadingsClient.java
│           │   │
│           │   ├── auth/
│           │   │   ├── AuthManager.java
│           │   │   └── CognitoConfig.java
│           │   │
│           │   ├── data/
│           │   │   ├── DatabaseHelper.java
│           │   │   ├── Reading.java
│           │   │   └── ReadingAdapter.java
│           │   │
│           │   ├── ui/
│           │   │   └── ProfileDrawerController.java
│           │   │
│           │   ├── service/
│           │   │   └── BackgroundRecordingService.java
│           │   │
│           │   └── util/
│           │       └── UserPrefs.java
│           │
│           ├── res/
│           │   ├── layout/
│           │   ├── values/
│           │   └── values-night/
│           │
│           └── AndroidManifest.xml
│
├── lambda/
│   ├── lambda_function.mjs
│   └── lambda_get_readings.mjs
│
├── assets/
│   ├── Analytics.jpeg
│   ├── Calibration.jpeg
│   ├── Guest_Dashboard.jpeg
│   ├── Heatmap.jpeg
│   ├── Login.jpeg
│   ├── OTP.jpeg
│   ├── Readings.jpeg
│   ├── Recording.jpeg
│   ├── SignUp.jpeg
│   ├── User_Dashboard.jpeg
│   ├── User_Profile.jpeg
│   └── Splash_Page.jpeg
│
└── README.md
```

---

## Prerequisites

Before setting up the project, ensure that the following requirements are satisfied:

- Android Studio Ladybug (2024.2) or newer
- Java Development Kit 17
- Minimum Android SDK: API 26 (Android 8.0)
- Target Android SDK: API 36
- Google Cloud account
- Google Maps API key
- AWS account
- Physical Android device or Android emulator with Google Play Services
- Internet connectivity for cloud-based features

A physical Android device is recommended for accurate testing of microphone and location-based functionality.

---

## Cloud Infrastructure Setup

### 1. Google Maps API

1. Open the [Google Cloud Console](https://console.cloud.google.com/).
2. Create a new Google Cloud project.
3. Navigate to **APIs & Services → Library**.
4. Search for **Maps SDK for Android**.
5. Enable the API.
6. Navigate to **APIs & Services → Credentials**.
7. Create a new API key.
8. Restrict the API key to the Android application and Maps SDK for Android.

Configure the key in `AndroidManifest.xml` using a securely configured manifest placeholder:

```xml
<meta-data
    android:name="com.google.android.geo.API_KEY"
    android:value="${MAPS_API_KEY}" />
```

Configure the corresponding Gradle manifest placeholder or use the Secrets Gradle Plugin to load the key from `local.properties`.

```properties
MAPS_API_KEY=YOUR_GOOGLE_MAPS_API_KEY
```

Do not commit real API keys to a public repository.

---

### 2. Amazon DynamoDB

Open the [AWS Management Console](https://console.aws.amazon.com/) and navigate to Amazon DynamoDB.

Create a table with the following configuration:

| Configuration | Value |
|---|---|
| Table Name | `noisemap-readings` |
| Partition Key | `readingsID` |
| Partition Key Type | String |
| Capacity Mode | On-demand |

The table stores noise readings uploaded by application users.

An example reading is shown below:

```json
{
  "readingsID": "sample-reading-001",
  "latitude": 12.93,
  "longitude": 77.62,
  "rmsValue": 1200.5,
  "timestamp": 1796600000000
}
```

---

### 3. AWS Lambda

The backend consists of two serverless Lambda functions.

#### Save Readings Function

| Configuration | Value |
|---|---|
| Function Name | `noisemap-save-reading` |
| Original Runtime | Node.js 20.x |
| Source File | `lambda/lambda_function.mjs` |
| HTTP Method | POST |
| DynamoDB Permission | `dynamodb:PutItem` |

Create the Lambda function and copy the contents of `lambda_function.mjs` into its source file.

Configure the environment variable:

```text
TABLE_NAME=noisemap-readings
```

Attach the following IAM policy to the Lambda execution role:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "dynamodb:PutItem",
      "Resource": "arn:aws:dynamodb:REGION:ACCOUNT_ID:table/noisemap-readings"
    }
  ]
}
```

#### Retrieve Readings Function

| Configuration | Value |
|---|---|
| Function Name | `noisemap-get-readings` |
| Original Runtime | Node.js 20.x |
| Source File | `lambda/lambda_get_readings.mjs` |
| HTTP Method | GET |
| Timeout | 15 seconds |
| DynamoDB Permission | `dynamodb:Scan` |

Configure the environment variable:

```text
TABLE_NAME=noisemap-readings
```

Attach the following IAM policy:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "dynamodb:Scan",
      "Resource": "arn:aws:dynamodb:REGION:ACCOUNT_ID:table/noisemap-readings"
    }
  ]
}
```

Replace `REGION` and `ACCOUNT_ID` with the corresponding AWS account details.

Both Lambda functions should also have the necessary CloudWatch logging permissions.

> For new deployments, select a currently supported Node.js Lambda runtime and verify compatibility with the existing backend code.

---

### 4. Amazon API Gateway

Create an HTTP API in Amazon API Gateway and configure the following routes:

| Method | Route | Lambda Integration |
|---|---|---|
| POST | `/readings` | `noisemap-save-reading` |
| GET | `/readings` | `noisemap-get-readings` |

Enable automatic deployment and copy the generated Invoke URL.

Example:

```text
https://YOUR_API_ID.execute-api.REGION.amazonaws.com
```

Update the endpoint in `CloudConfig.java`:

```java
public static final String READINGS_URL =
        "https://YOUR_API_ID.execute-api.REGION.amazonaws.com/readings";
```

---

### 5. Amazon Cognito

Amazon Cognito manages user registration, email verification and authentication.

Create a Cognito User Pool with the following configuration:

| Configuration | Value |
|---|---|
| User Pool Name | `noisemap-users` |
| App Client Name | `noisemap-android-client` |
| Sign-in Options | Username and Email |
| Self-service Registration | Enabled |
| Required Attribute | Email |
| Email Verification | Enabled |
| Client Type | Public Client |
| Client Secret | Disabled |

After creating the User Pool, obtain:

- User Pool ID
- App Client ID
- AWS Region

Update `CognitoConfig.java`:

```java
public static final String USER_POOL_ID =
        "YOUR_USER_POOL_ID";

public static final String APP_CLIENT_ID =
        "YOUR_APP_CLIENT_ID";

public static final String REGION =
        "YOUR_AWS_REGION";
```

Mobile applications should use a public Cognito app client without a client secret.

---

## Project Configuration

### Gradle Dependencies

Ensure the following dependencies are available in the application-level Gradle configuration:

```gradle
dependencies {

    implementation 'com.google.android.gms:play-services-maps:19.0.0'

    implementation 'com.google.android.gms:play-services-location:21.3.0'

    implementation 'androidx.recyclerview:recyclerview:1.3.2'

    implementation 'androidx.drawerlayout:drawerlayout:1.2.0'

    implementation 'com.github.PhilJay:MPAndroidChart:v3.1.0'

    implementation 'com.amazonaws:aws-android-sdk-cognitoidentityprovider:2.75.0'
}
```

Add the JitPack repository in `settings.gradle` if it is not already configured:

```gradle
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url 'https://jitpack.io' }
    }
}
```

Synchronise the Gradle project after completing the configuration.

### Configuration Files

| File | Configuration |
|---|---|
| `AndroidManifest.xml` | Google Maps configuration and application permissions |
| `CloudConfig.java` | AWS API Gateway endpoint |
| `CognitoConfig.java` | Cognito User Pool ID, App Client ID and region |
| `local.properties` | Local API key configuration |
| `app/build.gradle` | Application dependencies and build configuration |
| `settings.gradle` | Dependency repositories |

---

## Build and Run

### Step 1: Clone the Repository

```bash
git clone https://github.com/YOUR_USERNAME/YOUR_REPOSITORY.git
```

Navigate to the project directory:

```bash
cd YOUR_REPOSITORY
```

### Step 2: Open the Project

1. Launch Android Studio.
2. Select **Open Project**.
3. Navigate to the cloned repository.
4. Wait for Gradle synchronisation to complete.

### Step 3: Configure Cloud Services

Ensure that the following configurations are completed:

- [ ] Google Maps API key
- [ ] Amazon DynamoDB table
- [ ] AWS Lambda functions
- [ ] Amazon API Gateway endpoint
- [ ] Amazon Cognito User Pool
- [ ] IAM execution permissions
- [ ] Gradle dependencies

### Step 4: Connect an Android Device

For a physical Android device:

1. Enable Developer Options.
2. Enable USB Debugging.
3. Connect the device to the computer using USB.
4. Select the device in Android Studio.

Alternatively, create an Android emulator with Google Play Services.

### Step 5: Run the Application

Click the **Run** button in Android Studio.

Alternatively, build the debug APK using Gradle.

For Windows:

```powershell
.\gradlew.bat assembleDebug
```

For Linux or macOS:

```bash
./gradlew assembleDebug
```

The generated debug APK can be found at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Step 6: Start Monitoring

1. Launch the application.
2. Register or log in to an account.
3. Grant microphone and location permissions.
4. Complete microphone calibration.
5. Start recording environmental noise.
6. Explore the heatmap and analytics dashboard.

---

## API Endpoints

### POST `/readings`

Uploads a noise reading to the cloud database.

**Request Body:**

```json
{
  "readingsID": "reading-001",
  "latitude": 12.93,
  "longitude": 77.62,
  "rmsValue": 1200.5,
  "timestamp": 1796600000000
}
```

**Example Response:**

```json
{
  "message": "Reading saved"
}
```

### GET `/readings`

Retrieves crowdsourced noise readings for geographical visualisation.

#### Optional Query Parameters

| Parameter | Description |
|---|---|
| `since` | Retrieve readings after a specified timestamp |
| `minLat` | Minimum latitude |
| `maxLat` | Maximum latitude |
| `minLng` | Minimum longitude |
| `maxLng` | Maximum longitude |

**Example Request:**

```text
GET /readings?since=0
```

**Example Response:**

```json
{
  "count": 1,
  "readings": [
    {
      "readingsID": "reading-001",
      "latitude": 12.93,
      "longitude": 77.62,
      "rmsValue": 1200.5,
      "timestamp": 1796600000000
    }
  ]
}
```

### Testing the Backend

The backend can be tested independently using PowerShell.

```powershell
$url = "YOUR_API_GATEWAY_URL/readings"

$body = @{
    readingsID = "test-001"
    latitude   = 12.93
    longitude  = 77.62
    rmsValue   = 1200.5
    timestamp  = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
} | ConvertTo-Json -Compress

Invoke-RestMethod `
    -Uri $url `
    -Method POST `
    -Body $body `
    -ContentType "application/json"
```

Retrieve stored readings:

```powershell
Invoke-RestMethod -Uri "${url}?since=0" -Method GET
```

If API Gateway authentication is enabled, include the appropriate authorisation token when testing protected endpoints.

---

## Application Permissions

| Permission | Purpose |
|---|---|
| `RECORD_AUDIO` | Capture microphone audio |
| `ACCESS_FINE_LOCATION` | Obtain precise geographical coordinates |
| `ACCESS_COARSE_LOCATION` | Obtain approximate device location |
| `INTERNET` | Communicate with cloud services |
| `ACCESS_NETWORK_STATE` | Monitor network availability |
| `POST_NOTIFICATIONS` | Display noise alerts and service notifications |
| `FOREGROUND_SERVICE` | Run foreground monitoring services |
| `FOREGROUND_SERVICE_MICROPHONE` | Access the microphone during foreground recording |
| `FOREGROUND_SERVICE_LOCATION` | Access location during foreground recording |

---

## Security and Privacy

The application incorporates user authentication and cloud resource access management through AWS services.

Security considerations include:

- User authentication through Amazon Cognito.
- Email-based account verification.
- HTTPS communication through Amazon API Gateway.
- Separate local recording histories and preferences for individual users.
- Least-privilege IAM permissions for Lambda functions.
- Restricted Google Maps API keys.
- Android runtime permission management.
- Public Cognito app clients without embedded client secrets.

### Recommended Production Security

- Configure a Cognito JWT authorizer for protected API Gateway routes.
- Validate user identity and permissions on the backend.
- Implement API throttling and request validation.
- Avoid exposing personally identifiable location information.
- Never commit AWS access keys, passwords or unrestricted API keys.
- Configure AWS billing alerts and resource monitoring.

---

## Limitations

- Smartphone microphones vary in sensitivity and hardware characteristics.
- Estimated noise levels may differ between devices.
- Quiet-room calibration does not provide certified absolute dB SPL measurements.
- Heatmap values may vary depending on the viewing device's calibration.
- GPS accuracy depends on device hardware and environmental conditions.
- Heatmap coverage depends on the availability of crowdsourced readings.
- Cloud synchronisation requires internet connectivity.
- Background recording may be affected by Android restrictions and manufacturer-specific battery optimisation.
- DynamoDB table scans may become inefficient as the number of readings increases.
- AWS and Google Cloud usage may incur charges depending on service consumption.

NoiseMap is intended for indicative environmental noise monitoring and educational purposes rather than regulatory or professional acoustic measurements.

---

## Future Enhancements

- Machine learning-based environmental sound classification.
- Automatic identification of traffic, construction and industrial noise.
- Predictive noise pollution modelling.
- Time-based and date-based heatmap filtering.
- Historical noise pollution trend analysis.
- Adaptive geographical clustering.
- Geospatial database indexing for efficient cloud queries.
- Real-time heatmap updates.
- Noise pollution hotspot detection.
- Personalised noise exposure recommendations.
- Integration with external IoT noise monitoring sensors.
- Web-based administrative and analytical dashboard.
- Improved device-independent microphone calibration.
- Enhanced location privacy and anonymisation.

---

## Use Cases

NoiseMap can be applied in several environmental and urban monitoring scenarios:

- Urban noise pollution monitoring
- Smart city infrastructure
- University campus noise assessment
- Traffic noise analysis
- Residential noise monitoring
- Environmental research
- Public awareness initiatives
- Crowdsourced geographical data collection
- Identification of noise pollution hotspots

---

## Conclusion

NoiseMap demonstrates the integration of native Android development, mobile sensing, cloud computing, geographical visualisation and crowdsourced data collection to address the real-world problem of environmental noise pollution.

By combining an offline-first mobile application with a serverless AWS backend, the system provides an accessible foundation for collecting, managing and visualising urban noise data.

The project highlights the potential of smartphone-based sensing and cloud technologies in building scalable environmental monitoring solutions.

---

<p align="center">
  <b>NoiseMap — Measure. Map. Understand.</b>
</p>

<p align="center">
  Built using Android, AWS and Google Maps.
</p>