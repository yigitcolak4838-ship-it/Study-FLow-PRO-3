# StudyFlow PRO 3.0

Premium mor-siyah arayüzlü, Android telefon ve tabletler için tasarlanmış çalışma planlama uygulaması.

## Özellikler
- Ana panel ve hızlı erişim
- Görev ekleme, tamamlama ve XP kazanma
- Pomodoro odak sayacı (25/5)
- Haftalık ders programı görünümü
- Kütüphane alanı
- Profil ve ilerleme özeti
- Yerel SharedPreferences kaydı; temel görev verileri cihazda saklanır
- Yapay zekâ özelliği içermez

## APK oluşturma
1. Bu ZIP'i açın.
2. İçindeki dosyaları GitHub deponuzun kök dizinine yükleyin.
3. GitHub'da **Actions** sekmesine girin.
4. **Build StudyFlow PRO 3.0 APK** iş akışını seçip **Run workflow** düğmesine basın.
5. Tamamlandığında çalışma sayfasındaki **Artifacts** bölümünden `StudyFlow-PRO-3.0-APK` dosyasını indirin.
6. ZIP içindeki APK dosyasını Android cihazınıza aktarın ve kurun.

## Yerel derleme
Android Studio ile projeyi açın ve `:app:assembleDebug` görevini çalıştırın.

## Teknik bilgiler
- Kotlin
- Jetpack Compose / Material 3
- minSdk 24, targetSdk 35
- JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3

> Not: Bu 3.0 başlangıç paketi çalışır temel ekranları ve görev/Pomodoro akışını içerir. Ders programı düzenleme, gerçek PDF dosya içe aktarma, dışa aktarma/yedekleme ve ayrıntılı istatistikler sonraki geliştirme aşamalarında tamamlanmalıdır.
