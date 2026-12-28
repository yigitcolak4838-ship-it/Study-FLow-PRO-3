package com.studyflow.pro

object TopicCatalog {
    fun defaultTopics(): List<StudyTopic> {
        val groups = linkedMapOf(
            "TYT Matematik · 9–10. Sınıf" to listOf("Sayı kümeleri","Gerçek sayı aralıkları","Bölünebilme ve asal sayılar","Birinci dereceden denklemler ve eşitsizlikler","Mutlak değer","Üslü ve köklü ifadeler","Oran ve orantı","Sayı, kesir ve yaş problemleri","Yüzde, kâr-zarar ve karışım problemleri","Hareket ve işçi problemleri","Kümeler ve işlemler","Mantık ve önermeler","Fonksiyon kavramı","Doğrusal fonksiyonlar","Üçgenlerde temel kavramlar","Eşlik ve benzerlik","Dörtgenler ve çokgenler","Çember ve daire","Veri analizi","Olasılık"),
            "TYT Türkçe · 9–10. Sınıf" to listOf("Sözcükte anlam","Söz öbeklerinde anlam","Cümlede anlam","Paragrafta konu ve ana düşünce","Paragrafta yapı ve yardımcı düşünce","Anlatım biçimleri","Ses bilgisi","Yazım kuralları","Noktalama işaretleri","Sözcük türleri","Fiiller ve fiilimsiler","Cümlenin ögeleri","Cümle türleri","Anlatım bozuklukları","Metin türleri","Şiir bilgisi ve edebî sanatlar"),
            "TYT Fizik · 9–10. Sınıf" to listOf("Fizik bilimine giriş ve ölçme","Madde ve özkütle","Hareket ve kuvvet","Newton'un hareket yasaları","Enerji ve dönüşümleri","Isı, sıcaklık ve genleşme","Basınç ve kaldırma kuvveti","Dalgalar","Optik ve ışık","Elektrik ve manyetizma"),
            "TYT Kimya · 9–10. Sınıf" to listOf("Kimya bilimi ve laboratuvar güvenliği","Atom ve periyodik sistem","Kimyasal türler arası etkileşimler","Maddenin hâlleri","Doğa ve kimya","Kimyasal hesaplamalara giriş","Kimyanın temel kanunları","Karışımlar ve ayırma yöntemleri","Asitler, bazlar ve tuzlar","Günlük hayatta kimya"),
            "TYT Biyoloji · 9–10. Sınıf" to listOf("Yaşam bilimi ve canlıların ortak özellikleri","Canlıların temel bileşikleri","Hücre ve organeller","Hücre zarından madde geçişleri","Canlıların sınıflandırılması","Hücre bölünmeleri","Kalıtımın temel ilkeleri","Ekosistem ekolojisi","Çevre sorunları ve sürdürülebilirlik"),
            "TYT Tarih · 9–10. Sınıf" to listOf("Tarih bilimi ve zaman","İnsanlığın ilk dönemleri","Orta Çağ'da dünya","İlk ve Orta Çağlarda Türk dünyası","İslam medeniyetinin doğuşu","Türklerin İslamiyet'i kabulü","Selçuklu Türkiyesi","Beylikten devlete Osmanlı","Dünya gücü Osmanlı","Değişen dünya dengeleri"),
            "TYT Coğrafya · 9–10. Sınıf" to listOf("Coğrafyanın konusu ve bölümleri","Doğa ve insan etkileşimi","Dünya'nın şekli ve hareketleri","Koordinat sistemi ve harita bilgisi","Atmosfer ve iklim","İklim elemanları","Yeryüzü şekilleri ve iç kuvvetler","Dış kuvvetler","Nüfus ve yerleşme","Göçler ve ekonomik faaliyetler","Bölgeler ve ülkeler","Doğal afetler ve çevre"),
            "TYT Felsefe · 10. Sınıf" to listOf("Felsefenin konusu ve temel soruları","Felsefi düşüncenin özellikleri","Felsefe, bilim ve din ilişkisi","Bilgi felsefesi","Varlık felsefesi","Ahlak felsefesi","Sanat felsefesi","Din felsefesi","Siyaset felsefesi","Felsefi metin analizi"),
            "TYT Din Kültürü · 9–10. Sınıf" to listOf("Bilgi ve inanç","Din ve İslam","İslam ve ibadet","Gençlik ve değerler","Gönül coğrafyamız","Allah-insan ilişkisi","Hz. Muhammed ve gençlik","Kur'an'da bazı kavramlar","İnançla ilgili meseleler","İslam düşüncesinde yorumlar")
        )
        return groups.flatMap { (subject, titles) -> titles.map { StudyTopic(subject, it) } }
    }
}
