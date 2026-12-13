package com.example.data.seed

import com.example.data.db.DashboardTileConfigEntity
import com.example.data.db.ExamEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity

/**
 * Authoritative seed data for all 12 Subjects and all 225 Microthemes
 * extracted verbatim from Prelims_Microthemes (2008-26) Civilsdaily PDF.
 */
object MicrothemeSeedData {

    val defaultExams: List<ExamEntity> = listOf(
        ExamEntity(1L, "UPSC", "UPSC", "Union Public Service Commission", "", "#9255F5", 1, true),
        ExamEntity(2L, "GPSC", "GPSC", "Gujarat Public Service Commission", "", "#38BDF8", 2, true)
    )

    val subjects: List<SubjectEntity> = listOf(
        SubjectEntity(1L, "Polity", "ભારતીય રાજવ્યવસ્થા", "GS-II • Prelims", "#38BDF8", 1, false, 33, 226),
        SubjectEntity(2L, "Economics", "અર્થશાસ્ત્ર", "GS-III • Prelims", "#A855F7", 2, false, 28, 273),
        SubjectEntity(3L, "Geography", "ભૂગોળ", "GS-I • Prelims", "#D97706", 3, false, 23, 204),
        SubjectEntity(4L, "Agriculture", "કૃષિ", "GS-III • Prelims", "#6366F1", 4, false, 9, 83),
        SubjectEntity(5L, "Modern History", "આધુનિક ઇતિહાસ", "GS-I • Prelims", "#EF4444", 5, false, 16, 153),
        SubjectEntity(6L, "Environment", "પર્યાવરણ અને પરિસ્થિતિ", "GS-III • Prelims", "#10B981", 6, false, 20, 314),
        SubjectEntity(7L, "International Relations", "આંતરરાષ્ટ્રીય સંબંધો", "GS-II • Prelims", "#F97316", 7, false, 13, 152),
        SubjectEntity(8L, "Governance", "શાસન વ્યવસ્થા", "GS-II • Prelims", "#EC4899", 8, false, 15, 115),
        SubjectEntity(9L, "Art & Culture", "કલા અને સંસ્કૃતિ", "GS-I • Prelims", "#EAB308", 9, false, 34, 179),
        SubjectEntity(10L, "Science & Technology", "વિજ્ઞાન અને ટેકનોલોજી", "GS-III • Prelims", "#0EA5E9", 10, false, 23, 231),
        SubjectEntity(11L, "Off Topics", "વિવિધ / પ્રાસંગિક વિષયો", "Prelims", "#94A3B8", 11, false, 8, 61),
        SubjectEntity(12L, "Ethics", "નીતિશાસ્ત્ર (Ethics)", "GS-IV • Prelims", "#64748B", 12, false, 3, 3)
    )

    private fun m(id: Long, subjectId: Long, srNo: Int, name: String, qs: Int) =
        MicrothemeEntity(id = id, subjectId = subjectId, srNo = srNo, name = name, historicalQuestionCount = qs)

    val microthemes: List<MicrothemeEntity> = listOf(
        // 1. POLITY (33 Microthemes | 226 Qs)
        m(101, 1, 1, "Fundamental Rights and Duties", 21),
        m(102, 1, 2, "Political Theory", 21),
        m(103, 1, 3, "Judiciary", 19),
        m(104, 1, 4, "DPSP", 13),
        m(105, 1, 5, "Schedules/Parts", 13),
        m(106, 1, 6, "ParliamentxProcedures", 11),
        m(107, 1, 7, "Union and State Executive", 11),
        m(108, 1, 8, "5th & 6th Schedules", 10),
        m(109, 1, 9, "Local Self-Government", 9),
        m(110, 1, 10, "Non-Constitutional/Statutory Bodies", 9),
        m(111, 1, 11, "Types of Bills", 9),
        m(112, 1, 12, "\"Elections, Delimitation\"", 8),
        m(113, 1, 13, "Amendment", 7),
        m(114, 1, 14, "Governor", 7),
        m(115, 1, 15, "ParliamentXHouses", 6),
        m(116, 1, 16, "Finance Commission", 5),
        m(117, 1, 17, "ParliamentxBudget", 5),
        m(118, 1, 18, "ParliamentXCommittees", 5),
        m(119, 1, 19, "ParliamentxSpeaker", 5),
        m(120, 1, 20, "President Powers", 5),
        m(121, 1, 21, "Federalism", 4),
        m(122, 1, 22, "Preamble", 4),
        m(123, 1, 23, "Alternate Dispute Resolution", 3),
        m(124, 1, 24, "President Election", 3),
        m(125, 1, 25, "Attorney General", 2),
        m(126, 1, 26, "Emergency", 2),
        m(127, 1, 27, "Person in News", 2),
        m(128, 1, 28, "Writs", 2),
        m(129, 1, 29, "Citizenship", 1),
        m(130, 1, 30, "Comptroller and Auditor General CAG", 1),
        m(131, 1, 31, "States Reorganization", 1),
        m(132, 1, 32, "Tribunal", 1),
        m(133, 1, 33, "Various Acts", 1),

        // 2. ECONOMICS (28 Microthemes | 273 Qs)
        m(201, 2, 1, "\"Budget, Fiscal Policy\"", 33),
        m(202, 2, 2, "RBIXLiquidity Management", 20),
        m(203, 2, 3, "Finance/Capital Market", 19),
        m(204, 2, 4, "Banking Regulations", 17),
        m(205, 2, 5, "RBIxFunctions", 17),
        m(206, 2, 6, "Trade", 17),
        m(207, 2, 7, "Infrastructure Sector", 16),
        m(208, 2, 8, "\"Economic Growth,LPG,Planning\"", 14),
        m(209, 2, 9, "Inflation", 14),
        m(210, 2, 10, "\"Digital Payments,Digital Infrastructure\"", 13),
        m(211, 2, 11, "GST", 13),
        m(212, 2, 12, "National Income Accounting(GDP)", 11),
        m(213, 2, 13, "\"Financial Inclusion,PSL\"", 9),
        m(214, 2, 14, "Bonds", 9),
        m(215, 2, 15, "Differentiated Banks", 8),
        m(216, 2, 16, "Economic GrowthXFive Year Plans", 7),
        m(217, 2, 17, "\"BoP,FDI,FPI,External Financing\"", 6),
        m(218, 2, 18, "Investment Funds", 5),
        m(219, 2, 19, "\"Foreign Exchange,Currency Devaluation\"", 4),
        m(220, 2, 20, "Demographic Dividend", 4),
        m(221, 2, 21, "Economic Activities", 4),
        m(222, 2, 22, "Renewable Energy Sector", 4),
        m(223, 2, 23, "Health Indicators", 3),
        m(224, 2, 24, "\"Land Use,Planning\"", 2),
        m(225, 2, 25, "Food Processing Sector", 1),
        m(226, 2, 26, "Miscellaneous", 1),
        m(227, 2, 27, "Nuclear Energy Policy", 1),
        m(228, 2, 28, "Person in News", 1),

        // 3. GEOGRAPHY (23 Microthemes | 204 Qs)
        m(301, 3, 1, "World Geography:Map based Questions", 32),
        m(302, 3, 2, "\"Indian Geography:Rivers,Lakes\"", 30),
        m(303, 3, 3, "\"Oil,Natural Resources\"", 14),
        m(304, 3, 4, "Forests vegetation", 12),
        m(305, 3, 5, "\"World Geography: Rivers, Seas,Oceans\"", 11),
        m(306, 3, 6, "ClimatolgyXAtmosphere", 11),
        m(307, 3, 7, "Oceanography", 11),
        m(308, 3, 8, "\"Critical Minerals,Rare Earth,Other Minerals\"", 9),
        m(309, 3, 9, "Indian Geography:Map Based", 9),
        m(310, 3, 10, "\"Indian Geography:Mountains,Hills\"", 8),
        m(311, 3, 11, "Geomorphology", 8),
        m(312, 3, 12, "\"Universe, Solar System and Earth\"", 7),
        m(313, 3, 13, "\"World Geography: Minerals, Oil and other Natural Resources\"", 7),
        m(314, 3, 14, "Climate Type", 7),
        m(315, 3, 15, "ClimatologyXWind and Pressure Systems", 7),
        m(316, 3, 16, "ClimatologyXTemperature and Heat Budget", 5),
        m(317, 3, 17, "RiversXDams", 4),
        m(318, 3, 18, "World Geography:Solstice", 4),
        m(319, 3, 19, "\"ClimatologyXMonsoon,ENSO,IOD\"", 3),
        m(320, 3, 20, "\"Arctic, Antarctic\"", 2),
        m(321, 3, 21, "\"Choke Points,Connectivity Projects,Pipelines\"", 1),
        m(322, 3, 22, "International OrgXCritical Minerals", 1),
        m(323, 3, 23, "National Parks", 1),

        // 4. AGRICULTURE (9 Microthemes | 83 Qs)
        m(401, 4, 1, "Crop-specific details", 25),
        m(402, 4, 2, "Farming Techniques", 24),
        m(403, 4, 3, "SubsidiesXAgriculture", 12),
        m(404, 4, 4, "Soils", 11),
        m(405, 4, 5, "GM Crops", 7),
        m(406, 4, 6, "Agri-Marketing", 1),
        m(407, 4, 7, "Allied SectorXLivestock", 1),
        m(408, 4, 8, "Integrated Farming System", 1),
        m(409, 4, 9, "Person in News", 1),

        // 5. MODERN HISTORY (16 Microthemes | 153 Qs)
        m(501, 5, 1, "Freedom Movement Personalities", 32),
        m(502, 5, 2, "\"Council Acts, Commissions\"", 22),
        m(503, 5, 3, "Non-Congress Parties/Organizations", 14),
        m(504, 5, 4, "British Policies", 12),
        m(505, 5, 5, "Advent of Europeans", 10),
        m(506, 5, 6, "National Movement 1927-1932", 9),
        m(507, 5, 7, "British PoliciesXEconomic", 8),
        m(508, 5, 8, "MovementXSocial Reform", 8),
        m(509, 5, 9, "\"Bengal Partition,Swadeshi Boycott Movement\"", 7),
        m(510, 5, 10, "National Movement X Cripps Mission", 7),
        m(511, 5, 11, "QIM", 6),
        m(512, 5, 12, "\"MovementsXTribals, Peasant\"", 4),
        m(513, 5, 13, "Land Revenue Systems", 4),
        m(514, 5, 14, "Satyagrah", 4),
        m(515, 5, 15, "Non-Cooperation Movement", 3),
        m(516, 5, 16, "Revolutionary Movement", 3),

        // 6. ENVIRONMENT (20 Microthemes | 314 Qs)
        m(601, 6, 1, "PollutionXSources", 35),
        m(602, 6, 2, "\"International Org,TreatiesXEnvironment\"", 28),
        m(603, 6, 3, "Rio Family/UNFCCC/IPCC", 26),
        m(604, 6, 4, "SpeciesXPeculiar features", 23),
        m(605, 6, 5, "SpeciesXPlants", 19),
        m(606, 6, 6, "Ecological Theory", 17),
        m(607, 6, 7, "Indian Environment Acts", 17),
        m(608, 6, 8, "National Parks", 17),
        m(609, 6, 9, "SpeciesXHabitat", 16),
        m(610, 6, 10, "PollutionXImpact & remediation", 15),
        m(611, 6, 11, "Flagship SpeciesXCharacteristics", 14),
        m(612, 6, 12, "India Environmental Policy/Body", 14),
        m(613, 6, 13, "Biofertilizers/Fuels", 13),
        m(614, 6, 14, "Marine Ecosystem", 13),
        m(615, 6, 15, "Climate Change", 11),
        m(616, 6, 16, "SpeciesXThreats and Conservation efforts", 10),
        m(617, 6, 17, "SpeciesXExotic/Invasive", 9),
        m(618, 6, 18, "Wetlands", 8),
        m(619, 6, 19, "Biodiversity", 6),
        m(620, 6, 20, "PollutionXAcid Rain", 3),

        // 7. INTERNATIONAL RELATIONS (13 Microthemes | 152 Qs)
        m(701, 7, 1, "\"United Nations,Agencies,Adjacent Bodies\"", 29),
        m(702, 7, 2, "GroupingsXRegional", 25),
        m(703, 7, 3, "Conflict Zones/Areas of Interest broad-based", 22),
        m(704, 7, 4, "\"International Reports,Indices\"", 16),
        m(705, 7, 5, "\"World Bank,IMF,ADB,International Finance\"", 14),
        m(706, 7, 6, "GroupingsXNeighbourhood", 12),
        m(707, 7, 7, "\"International Org,TreatiesXNuclear\"", 10),
        m(708, 7, 8, "\"International Initiatives(NGO,Export Control Regimes)\"", 9),
        m(709, 7, 9, "\"Choke Points,Connectivity Projects,Pipelines\"", 8),
        m(710, 7, 10, "WTO", 3),
        m(711, 7, 11, "International OrgXCritical Minerals", 2),
        m(712, 7, 12, "Bilateral Relations", 1),
        m(713, 7, 13, "BilateralXNeighbourhood", 1),

        // 8. GOVERNANCE (15 Microthemes | 115 Qs)
        m(801, 8, 1, "Govt. Programs", 22),
        m(802, 8, 2, "Domestic Bodies/Agencies", 16),
        m(803, 8, 3, "SchemeXRural/Agri", 11),
        m(804, 8, 4, "SchemeXInsurance", 10),
        m(805, 8, 5, "SchemeXHealth", 9),
        m(806, 8, 6, "SchemeXHR", 8),
        m(807, 8, 7, "Census", 7),
        m(808, 8, 8, "SchemeXVulnerable", 7),
        m(809, 8, 9, "Certification/Promotional Bodies", 6),
        m(810, 8, 10, "Various Acts", 6),
        m(811, 8, 11, "Defence", 4),
        m(812, 8, 12, "SchemeXAADHAR", 3),
        m(813, 8, 13, "SchemeXFinance", 3),
        m(814, 8, 14, "Disabled", 2),
        m(815, 8, 15, "Non-Constitutional/Statutory Bodies", 1),

        // 9. ART AND CULTURE (34 Microthemes | 179 Qs)
        m(901, 9, 1, "SourcesXLiterature", 13),
        m(902, 9, 2, "BuddhismXPhilosophy", 11),
        m(903, 9, 3, "ArchitectureXTemple", 10),
        m(904, 9, 4, "ArtXMusic", 9),
        m(905, 9, 5, "Medieval Administration", 9),
        m(906, 9, 6, "\"ArchitectureXCaves,Rock-cut\"", 8),
        m(907, 9, 7, "JainismXphilosophy", 8),
        m(908, 9, 8, "Regional Kingdom", 8),
        m(909, 9, 9, "ArtXPainting", 7),
        m(910, 9, 10, "Historical Terms", 7),
        m(911, 9, 11, "Indus Valley Civilization", 7),
        m(912, 9, 12, "AdministrationXGupta", 6),
        m(913, 9, 13, "Art forms", 6),
        m(914, 9, 14, "Bhakti and Sufi Movements", 6),
        m(915, 9, 15, "Historical Sites", 6),
        m(916, 9, 16, "BuddhismXPlaces", 5),
        m(917, 9, 17, "Historical SitesXUNESCO", 5),
        m(918, 9, 18, "KingdomXVijayanagara", 5),
        m(919, 9, 19, "Tribes in News", 5),
        m(920, 9, 20, "Foreign Travellers", 4),
        m(921, 9, 21, "Historical SitesXAshoka", 4),
        m(922, 9, 22, "KingdomXInvasion", 4),
        m(923, 9, 23, "Vedic Culture", 4),
        m(924, 9, 24, "Art formsXDance", 3),
        m(925, 9, 25, "Buddhism and Jainism", 3),
        m(926, 9, 26, "Festivals", 3),
        m(927, 9, 27, "Historical SitesXPorts", 3),
        m(928, 9, 28, "\"Ancient HistoryxEducation,Science,Medicine\"", 2),
        m(929, 9, 29, "Medieval Architecture", 2),
        m(930, 9, 30, "Philosophical Schools", 2),
        m(931, 9, 31, "\"Indian Geography:Rivers,Lakes\"", 1),
        m(932, 9, 32, "KingdomsXChola", 1),
        m(933, 9, 33, "Miscellaneous", 1),
        m(934, 9, 34, "Sculptures", 1),

        // 10. SCIENCE AND TECHNOLOGY (23 Microthemes | 231 Qs)
        m(1001, 10, 1, "\"Genetics,Biotechnology\"", 26),
        m(1002, 10, 2, "PhysicsXGeneral", 24),
        m(1003, 10, 3, "Defence", 20),
        m(1004, 10, 4, "Specific Diseases", 18),
        m(1005, 10, 5, "\"Biology,Human Physiology\"", 15),
        m(1006, 10, 6, "Chemistry", 14),
        m(1007, 10, 7, "Emerging TechXCommunication", 14),
        m(1008, 10, 8, "Emerging TechXIT", 14),
        m(1009, 10, 9, "Renewable Energy Technology", 14),
        m(1010, 10, 10, "Space ProgramsXIND", 12),
        m(1011, 10, 11, "SpaceXTheory", 10),
        m(1012, 10, 12, "Space ProgramsXIntl", 9),
        m(1013, 10, 13, "PhysicsXLight energy", 8),
        m(1014, 10, 14, "\"Blockchain,Cryptocurrency\"", 6),
        m(1015, 10, 15, "\"Nanotechnology,Carbon\"", 5),
        m(1016, 10, 16, "Nuclear Energy Technology", 5),
        m(1017, 10, 17, "Emerging TechXSpace", 4),
        m(1018, 10, 18, "AI", 3),
        m(1019, 10, 19, "Nobel Prizes", 3),
        m(1020, 10, 20, "Vaccines", 3),
        m(1021, 10, 21, "EVs", 2),
        m(1022, 10, 22, "Certification/Promotional Bodies", 1),
        m(1023, 10, 23, "Miscellaneous", 1),

        // 11. OFF TOPICS (8 Microthemes | 61 Qs)
        m(1101, 11, 1, "Person in News", 16),
        m(1102, 11, 2, "Sports", 16),
        m(1103, 11, 3, "\"National,International Prize(Not Nobel)\"", 11),
        m(1104, 11, 4, "Books", 7),
        m(1105, 11, 5, "Corporate Companies", 6),
        m(1106, 11, 6, "Domestic Bodies/Agencies", 2),
        m(1107, 11, 7, "Miscellaneous", 2),
        m(1108, 11, 8, "Nobel Prizes", 1),

        // 12. ETHICS (3 Microthemes | 3 Qs)
        m(1201, 12, 1, "Accountability and Ethical Governance", 1),
        m(1202, 12, 2, "Conflict of Interest", 1),
        m(1203, 12, 3, "Ethical Dilemma Resolution", 1)
    )

    val defaultLibraryFolders: List<LibraryFolderEntity> = listOf(
        LibraryFolderEntity(id = 1L, name = "NCERT", parentFolderId = null, isSystemDefault = true),
        LibraryFolderEntity(id = 2L, name = "Standard Books", parentFolderId = null, isSystemDefault = true),
        LibraryFolderEntity(id = 3L, name = "PYQ Papers", parentFolderId = null, isSystemDefault = true),
        LibraryFolderEntity(id = 4L, name = "Current Affairs", parentFolderId = null, isSystemDefault = true),
        LibraryFolderEntity(id = 5L, name = "Mains Answer Writing", parentFolderId = null, isSystemDefault = true),
        LibraryFolderEntity(id = 6L, name = "Personal Notes", parentFolderId = null, isSystemDefault = true),
        LibraryFolderEntity(id = 7L, name = "Other", parentFolderId = null, isSystemDefault = true)
    )

    val defaultDashboardTiles: List<DashboardTileConfigEntity> = listOf(
        DashboardTileConfigEntity(1L, "microthemes", "માઇક્રોથીમ્સ (225)", "12 વિષયો • 2008–26", "microthemes", 1, true, false, "#38BDF8"),
        DashboardTileConfigEntity(2L, "flashcards", "ફ્લેશ કાર્ડ્સ", "લાઇટનર • અંતરાલ પુનરાવર્તન", "flashcards", 2, true, false, "#8A6BFF"),
        DashboardTileConfigEntity(3L, "pyq_bank", "PYQ બેંક & પ્રેક્ટિસ", "2013–24 પ્રશ્નો • PDF ઇમ્પોર્ટ", "pyq_bank", 3, true, false, "#F5A623"),
        DashboardTileConfigEntity(4L, "planner", "સ્ટડી પ્લાનર", "કેલેન્ડર • રિવિઝન શેડ્યૂલ", "planner", 4, true, false, "#10B981"),
        DashboardTileConfigEntity(5L, "mcq_test", "MCQ ટેસ્ટ સેન્ટર", "કસ્ટમ ટેસ્ટ • પરિણામ વિશ્લેષણ", "mcq_test", 5, true, false, "#EC4899"),
        DashboardTileConfigEntity(6L, "linked_pyq", "લિંક્ડ PYQs", "પ્રશ્ન જોડાણ & નોંધ", "linked_pyq", 6, true, false, "#A855F7"),
        DashboardTileConfigEntity(7L, "mains", "મેઇન્સ જવાબ લેખન", "GS 1–4 • Essay • Fatal5", "mains", 7, true, false, "#F97316"),
        DashboardTileConfigEntity(8L, "library", "માય સ્ટડી લાઇબ્રેરી", "NCERT • Books • PDF & Notes", "library", 8, true, false, "#14B8A6")
    )

    val motivationalQuotes: List<Pair<String, String>> = listOf(
        "તમારા સપના એટલા મોટા હોવા જોઈએ કે ઊંઘ પણ તમારી રજા લઈને આવે." to "આજનો દિવસ તમારા સપના તરફનું એક મહત્વપૂર્ણ ડગલું છે.",
        "સતત નાના પ્રયત્નો જ એક દિવસ મોટી સફળતાનું નિર્માણ કરે છે." to "દરેક માઇક્રોથીમ અને PYQ તમને લક્ષ્યની વધુ નજીક લાવે છે.",
        "પરિણામની ચિંતા કર્યા વિના આજની તૈયારીને શ્રેષ્ઠ બનાવો." to "નિયમિત પુનરાવર્તન (Revision) એ UPSC સફળતાની ચાવી છે.",
        "સંઘર્ષ જેટલો મજબૂત હશે, સફળતા તેટલી જ ભવ્ય હશે." to "આજના ટાર્ગેટ પૂર્ણ કરીને તમારી સ્ટ્રીક જાળવી રાખો."
    )
}
