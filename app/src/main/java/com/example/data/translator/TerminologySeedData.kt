package com.example.data.translator

import com.example.data.db.TerminologyEntryEntity

object TerminologySeedData {
    val allSubjectCategories = listOf(
        "Indian Polity",
        "Constitution",
        "Indian History",
        "Ancient History",
        "Medieval History",
        "Modern History",
        "Geography",
        "Indian Economy",
        "Environment",
        "Science and Technology",
        "Art and Culture",
        "International Relations",
        "Ethics",
        "Governance",
        "General"
    )

    val defaultEntries: List<TerminologyEntryEntity> by lazy {
        listOf(
            // Indian Polity & Constitution
            e("Constitution", "Fundamental Rights", "મૂળભૂત અધિકારો"),
            e("Constitution", "Directive Principles", "રાજ્યનીતિના માર્ગદર્શક સિદ્ધાંતો"),
            e("Constitution", "Fundamental Duties", "મૂળભૂત ફરજો"),
            e("Constitution", "Constitutional Amendment", "બંધારણીય સુધારો"),
            e("Constitution", "Preamble", "આમુખ"),
            e("Constitution", "Basic Structure", "મૂળભૂત માળખું"),
            e("Constitution", "Writ Jurisdiction", "રીટ અધિકારક્ષેત્ર"),
            e("Indian Polity", "Federalism", "સંઘવાદ"),
            e("Indian Polity", "Cooperative Federalism", "સહકારી સંઘવાદ"),
            e("Indian Polity", "Sovereignty", "સાર્વભૌમત્વ"),
            e("Indian Polity", "Secularism", "બિનસાંપ્રદાયિકતા"),
            e("Indian Polity", "Judicial Review", "ન્યાયિક સમીક્ષા"),
            e("Indian Polity", "Judicial Activism", "ન્યાયિક સક્રિયતા"),
            e("Indian Polity", "Parliamentary System", "સંસદીય પદ્ધતિ"),
            e("Indian Polity", "Separation of Powers", "સત્તાનું વિભાજન"),
            e("Indian Polity", "Checks and Balances", "નિયંત્રણ અને સંતુલન"),
            e("Indian Polity", "Ordinance", "વટહુકમ"),
            e("Indian Polity", "Money Bill", "નાણાકીય ખરડો"),
            e("Indian Polity", "Anti-Defection Law", "પક્ષપલટા વિરોધી કાયદો"),
            e("Indian Polity", "Election Commission", "ચૂંટણી પંચ"),
            e("Indian Polity", "Panchayati Raj", "પંચાયતી રાજ"),
            e("Indian Polity", "Impeachment", "મહાભિયોગ"),
            // Governance & Ethics
            e("Governance", "Accountability", "જવાબદારી"),
            e("Governance", "Transparency", "પારદર્શિતા"),
            e("Governance", "Good Governance", "સુશાસન"),
            e("Governance", "Citizen Charter", "નાગરિક અધિકારપત્ર"),
            e("Governance", "Decentralization", "વિકેન્દ્રીકરણ"),
            e("Governance", "Social Audit", "સામાજિક ઓડિટ"),
            e("Ethics", "Integrity", "નિષ્ઠા / પ્રામાણિકતા"),
            e("Ethics", "Objectivity", "વસ્તુનિષ્ઠતા"),
            e("Ethics", "Emotional Intelligence", "ભાવનાત્મક બુદ્ધિમત્તા"),
            e("Ethics", "Conflict of Interest", "હિતોનો સંઘર્ષ"),
            e("Ethics", "Probity in Governance", "શાસનમાં શુદ્ધતા અને પ્રામાણિકતા"),
            e("Ethics", "Empathy", "સહાનુભૂતિ"),
            // Indian History (Ancient, Medieval, Modern)
            e("Ancient History", "Indus Valley Civilization", "સિંધુ ખીણની સંસ્કૃતિ"),
            e("Ancient History", "Vedic Period", "વૈદિક કાળ"),
            e("Ancient History", "Dhamma", "ધમ્મ"),
            e("Ancient History", "Mahajanapadas", "મહાજનપદ"),
            e("Medieval History", "Bhakti Movement", "ભક્તિ આંદોલન"),
            e("Medieval History", "Mansabdari System", "મનસબદારી પ્રથા"),
            e("Medieval History", "Iqta System", "ઇક્તા પ્રથા"),
            e("Modern History", "Non-Cooperation Movement", "અસહકાર આંદોલન"),
            e("Modern History", "Civil Disobedience", "સવિનય કાનૂનભંગ"),
            e("Modern History", "Permanent Settlement", "કાયમી જમાબંધી"),
            e("Modern History", "Drain of Wealth", "સંપત્તિનું વહન / નિષ્કાસન"),
            e("Indian History", "Nationalism", "રાષ્ટ્રવાદ"),
            e("Indian History", "Colonialism", "સંસ્થાનવાદ"),
            // Geography
            e("Geography", "Plate Tectonics", "પ્લેટ ટેક્ટોનિક્સ (ભૂગર્ભ તકતી વિવર્તન)"),
            e("Geography", "Monsoon", "ચોમાસું"),
            e("Geography", "El Nino", "અલ નીનો"),
            e("Geography", "Watershed Management", "જળસંચય અને વોટરશેડ વ્યવસ્થાપન"),
            e("Geography", "Biodiversity Hotspot", "જૈવવિવિધતા હોટસ્પોટ"),
            e("Geography", "Alluvial Soil", "કાંપની જમીન"),
            // Indian Economy
            e("Indian Economy", "Gross Domestic Product", "કુલ ઘરેલુ ઉત્પાદન (GDP)"),
            e("Indian Economy", "Fiscal Deficit", "રાજકોષીય ખાધ"),
            e("Indian Economy", "Monetary Policy", "નાણાકીય નીતિ"),
            e("Indian Economy", "Inflation", "ફુગાવો"),
            e("Indian Economy", "Financial Inclusion", "નાણાકીય સમાવેશીકરણ"),
            e("Indian Economy", "Current Account Deficit", "ચાલુ ખાતાની ખાધ"),
            e("Indian Economy", "Minimum Support Price", "લઘુત્તમ ટેકાના ભાવ (MSP)"),
            e("Indian Economy", "Disinvestment", "વિનિવેશ"),
            // Environment
            e("Environment", "Climate Change", "જળવાયુ પરિવર્તન"),
            e("Environment", "Carbon Footprint", "કાર્બન ફૂટપ્રિન્ટ"),
            e("Environment", "Sustainable Development", "ટકાઉ વિકાસ"),
            e("Environment", "Ecological Niche", "પારિસ્થિતિક સ્થાન / નિકેત"),
            e("Environment", "Eutrophication", "સુપોષણ (યુટ્રોફિકેશન)"),
            e("Environment", "Ramsar Convention", "રામસર સંમેલન"),
            // Science & Technology
            e("Science and Technology", "Artificial Intelligence", "કૃત્રિમ બુદ્ધિમત્તા (AI)"),
            e("Science and Technology", "Gene Editing", "જીન એડિટિંગ"),
            e("Science and Technology", "Quantum Computing", "ક્વોન્ટમ કમ્પ્યુટિંગ"),
            e("Science and Technology", "Nanotechnology", "નેનોટેકનોલોજી"),
            e("Science and Technology", "Geostationary Orbit", "ભૂ-સ્થિર કક્ષા"),
            // Art & Culture
            e("Art and Culture", "Nagara Style", "નાગર શૈલી"),
            e("Art and Culture", "Dravida Style", "દ્રવિડ શૈલી"),
            e("Art and Culture", "Intangible Cultural Heritage", "અમૂર્ત સાંસ્કૃતિક વારસો"),
            e("Art and Culture", "Classical Dance", "શાસ્ત્રીય નૃત્ય"),
            // International Relations
            e("International Relations", "Strategic Autonomy", "વ્યૂહાત્મક સ્વાયત્તતા"),
            e("International Relations", "Multilateralism", "બહુપક્ષીયવાદ"),
            e("International Relations", "Bilateral Relations", "દ્વિપક્ષીય સંબંધો"),
            e("International Relations", "Global South", "ગ્લોબલ સાઉથ"),
            e("International Relations", "Non-Aligned Movement", "બિનજોડાણવાદી ચળવળ (NAM)")
        )
    }

    private fun e(subject: String, en: String, gu: String) = TerminologyEntryEntity(
        subjectCategory = subject,
        englishTerm = en,
        gujaratiTerm = gu,
        includeEnglishInParentheses = true,
        isDefault = true
    )
}
