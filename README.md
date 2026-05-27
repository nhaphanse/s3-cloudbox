# S3 CloudBox

A lightweight, cross-platform desktop file manager for Amazon S3 and S3-compatible storage (AWS, MinIO, Cloudflare R2, etc.).

Built with Kotlin Multiplatform + Jetpack Compose Desktop.

## Features

- **Connect** to any S3-compatible endpoint using access key credentials
- **Browse** objects/files in your S3 buckets
- **Upload** files with progress tracking
- **Download** files with progress tracking
- **Delete** objects from buckets

## Tech Stack

- Kotlin Multiplatform (JVM target)
- Jetpack Compose Desktop (Material 3 UI)
- AWS SDK for Kotlin (`aws.sdk.kotlin:s3`)

## Supported Platforms

- macOS (.dmg)
- Windows (.msi)
- Linux (.deb)

## Screenshots

### Storage connection setup

![Storage connection setup](assets/screenshot-connection.png)

### Bucket browser

![Bucket browser](assets/screenshot-browser.png)

## Build and Run

### Development

- macOS/Linux:
  ```shell
  ./gradlew :composeApp:run
  ```
- Windows:
  ```shell
  .\gradlew.bat :composeApp:run
  ```

### Package Installer

- macOS:
  ```shell
  ./gradlew :composeApp:packageDmg
  ```
- Windows:
  ```shell
  .\gradlew.bat :composeApp:packageMsi
  ```
- Linux:
  ```shell
  ./gradlew :composeApp:packageDeb
  ```
