package com.compass.app.utils

import androidx.compose.runtime.Immutable

@Immutable
data class WorldCity(
    val id: String,
    val name: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String,
    val elevationMeters: Double = 0.0,
)

/**
 * Offline catalog of 64 major Indian and world cities with accurate coordinates and IANA time zones
 * for Panchang and Prayer Times when GPS is unavailable or when planning for another city.
 */
object WorldCitiesCatalog {

    val cities: List<WorldCity> = listOf(
        // India (52 cities)
        WorldCity("in_delhi", "New Delhi", "India", 28.6139, 77.2090, "Asia/Kolkata", 216.0),
        WorldCity("in_mumbai", "Mumbai", "India", 19.0760, 72.8777, "Asia/Kolkata", 14.0),
        WorldCity("in_bengaluru", "Bengaluru", "India", 12.9716, 77.5946, "Asia/Kolkata", 920.0),
        WorldCity("in_kolkata", "Kolkata", "India", 22.5726, 88.3639, "Asia/Kolkata", 9.0),
        WorldCity("in_chennai", "Chennai", "India", 13.0827, 80.2707, "Asia/Kolkata", 6.0),
        WorldCity("in_hyderabad", "Hyderabad", "India", 17.3850, 78.4867, "Asia/Kolkata", 505.0),
        WorldCity("in_varanasi", "Varanasi", "India", 25.3176, 82.9739, "Asia/Kolkata", 81.0),
        WorldCity("in_ujjain", "Ujjain", "India", 23.1765, 75.7885, "Asia/Kolkata", 494.0),
        WorldCity("in_jaipur", "Jaipur", "India", 26.9124, 75.7873, "Asia/Kolkata", 431.0),
        WorldCity("in_ahmedabad", "Ahmedabad", "India", 23.0225, 72.5714, "Asia/Kolkata", 53.0),
        WorldCity("in_pune", "Pune", "India", 18.5204, 73.8567, "Asia/Kolkata", 560.0),
        WorldCity("in_lucknow", "Lucknow", "India", 26.8467, 80.9462, "Asia/Kolkata", 123.0),
        WorldCity("in_kanpur", "Kanpur", "India", 26.4499, 80.3319, "Asia/Kolkata", 126.0),
        WorldCity("in_agra", "Agra", "India", 27.1767, 78.0081, "Asia/Kolkata", 171.0),
        WorldCity("in_meerut", "Meerut", "India", 28.9845, 77.7064, "Asia/Kolkata", 224.0),
        WorldCity("in_gorakhpur", "Gorakhpur", "India", 26.7606, 83.3732, "Asia/Kolkata", 84.0),
        WorldCity("in_jhansi", "Jhansi", "India", 25.4484, 78.5685, "Asia/Kolkata", 285.0),
        WorldCity("in_mirzapur", "Mirzapur", "India", 25.1337, 82.5644, "Asia/Kolkata", 80.0),
        WorldCity("in_pratapgarh", "Pratapgarh", "India", 25.9154, 81.9969, "Asia/Kolkata", 92.0),
        WorldCity("in_raebareli", "Raebareli", "India", 26.2345, 81.2409, "Asia/Kolkata", 100.0),
        WorldCity("in_sultanpur", "Sultanpur", "India", 26.2648, 82.0727, "Asia/Kolkata", 95.0),
        WorldCity("in_jaunpur", "Jaunpur", "India", 25.7464, 82.6837, "Asia/Kolkata", 82.0),
        WorldCity("in_fatehpur", "Fatehpur", "India", 25.9284, 80.8127, "Asia/Kolkata", 110.0),
        WorldCity("in_banda", "Banda", "India", 25.4754, 80.3358, "Asia/Kolkata", 123.0),
        WorldCity("in_chitrakoot", "Chitrakoot", "India", 25.1997, 80.8548, "Asia/Kolkata", 132.0),
        WorldCity("in_rewa", "Rewa", "India", 24.5362, 81.3037, "Asia/Kolkata", 304.0),
        WorldCity("in_satna", "Satna", "India", 24.5797, 80.8322, "Asia/Kolkata", 315.0),
        WorldCity("in_jabalpur", "Jabalpur", "India", 23.1815, 79.9864, "Asia/Kolkata", 412.0),
        WorldCity("in_gwalior", "Gwalior", "India", 26.2183, 78.1828, "Asia/Kolkata", 197.0),
        WorldCity("in_patna", "Patna", "India", 25.5941, 85.1376, "Asia/Kolkata", 53.0),
        WorldCity("in_ranchi", "Ranchi", "India", 23.3441, 85.3096, "Asia/Kolkata", 651.0),
        WorldCity("in_raipur", "Raipur", "India", 21.2514, 81.6296, "Asia/Kolkata", 298.0),
        WorldCity("in_bhopal", "Bhopal", "India", 23.2599, 77.4126, "Asia/Kolkata", 527.0),
        WorldCity("in_indore", "Indore", "India", 22.7196, 75.8577, "Asia/Kolkata", 553.0),
        WorldCity("in_surat", "Surat", "India", 21.1702, 72.8311, "Asia/Kolkata", 13.0),
        WorldCity("in_vadodara", "Vadodara", "India", 22.3072, 73.1812, "Asia/Kolkata", 39.0),
        WorldCity("in_rajkot", "Rajkot", "India", 22.3039, 70.8022, "Asia/Kolkata", 128.0),
        WorldCity("in_nashik", "Nashik", "India", 19.9975, 73.7898, "Asia/Kolkata", 584.0),
        WorldCity("in_nagpur", "Nagpur", "India", 21.1458, 79.0882, "Asia/Kolkata", 310.0),
        WorldCity("in_chandigarh", "Chandigarh", "India", 30.7333, 76.7794, "Asia/Kolkata", 321.0),
        WorldCity("in_dehradun", "Dehradun", "India", 30.3165, 78.0322, "Asia/Kolkata", 435.0),
        WorldCity("in_amritsar", "Amritsar", "India", 31.6340, 74.8723, "Asia/Kolkata", 234.0),
        WorldCity("in_srinagar", "Srinagar", "India", 34.0837, 74.7973, "Asia/Kolkata", 1585.0),
        WorldCity("in_ayodhya", "Ayodhya", "India", 26.7922, 82.1998, "Asia/Kolkata", 93.0),
        WorldCity("in_prayagraj", "Prayagraj", "India", 25.4358, 81.8463, "Asia/Kolkata", 98.0),
        WorldCity("in_kochi", "Kochi", "India", 9.9312, 76.2673, "Asia/Kolkata", 2.0),
        WorldCity("in_coimbatore", "Coimbatore", "India", 11.0168, 76.9558, "Asia/Kolkata", 411.0),
        WorldCity("in_madurai", "Madurai", "India", 9.9252, 78.1198, "Asia/Kolkata", 134.0),
        WorldCity("in_visakhapatnam", "Visakhapatnam", "India", 17.6868, 83.2185, "Asia/Kolkata", 45.0),
        WorldCity("in_trivandrum", "Thiruvananthapuram", "India", 8.5241, 76.9366, "Asia/Kolkata", 10.0),
        WorldCity("in_guwahati", "Guwahati", "India", 26.1445, 91.7362, "Asia/Kolkata", 55.0),
        WorldCity("in_bhubaneswar", "Bhubaneswar", "India", 20.2961, 85.8245, "Asia/Kolkata", 45.0),

        // South & Southeast Asia (9 cities)
        WorldCity("pk_karachi", "Karachi", "Pakistan", 24.8607, 67.0011, "Asia/Karachi", 8.0),
        WorldCity("pk_lahore", "Lahore", "Pakistan", 31.5204, 74.3587, "Asia/Karachi", 217.0),
        WorldCity("pk_islamabad", "Islamabad", "Pakistan", 33.6844, 73.0479, "Asia/Karachi", 507.0),
        WorldCity("bd_dhaka", "Dhaka", "Bangladesh", 23.8103, 90.4125, "Asia/Dhaka", 4.0),
        WorldCity("np_kathmandu", "Kathmandu", "Nepal", 27.7172, 85.3240, "Asia/Kathmandu", 1400.0),
        WorldCity("lk_colombo", "Colombo", "Sri Lanka", 6.9271, 79.8612, "Asia/Colombo", 4.0),
        WorldCity("sg_singapore", "Singapore", "Singapore", 1.3521, 103.8198, "Asia/Singapore", 15.0),
        WorldCity("my_kualalumpur", "Kuala Lumpur", "Malaysia", 3.1390, 101.6869, "Asia/Kuala_Lumpur", 66.0),
        WorldCity("id_jakarta", "Jakarta", "Indonesia", -6.2088, 106.8456, "Asia/Jakarta", 8.0),

        // Middle East & Africa (11 cities)
        WorldCity("sa_makkah", "Makkah", "Saudi Arabia", 21.4225, 39.8262, "Asia/Riyadh", 277.0),
        WorldCity("sa_madinah", "Madinah", "Saudi Arabia", 24.4672, 39.6111, "Asia/Riyadh", 608.0),
        WorldCity("sa_riyadh", "Riyadh", "Saudi Arabia", 24.7136, 46.6753, "Asia/Riyadh", 612.0),
        WorldCity("ae_dubai", "Dubai", "UAE", 25.2048, 55.2708, "Asia/Dubai", 5.0),
        WorldCity("ae_abudhabi", "Abu Dhabi", "UAE", 24.4539, 54.3773, "Asia/Dubai", 6.0),
        WorldCity("qa_doha", "Doha", "Qatar", 25.2854, 51.5310, "Asia/Qatar", 10.0),
        WorldCity("kw_kuwait", "Kuwait City", "Kuwait", 29.3759, 47.9774, "Asia/Kuwait", 16.0),
        WorldCity("eg_cairo", "Cairo", "Egypt", 30.0444, 31.2357, "Africa/Cairo", 23.0),
        WorldCity("tr_istanbul", "Istanbul", "Turkey", 41.0082, 28.9784, "Europe/Istanbul", 40.0),
        WorldCity("ke_nairobi", "Nairobi", "Kenya", -1.2921, 36.8219, "Africa/Nairobi", 1795.0),
        WorldCity("za_johannesburg", "Johannesburg", "South Africa", -26.2041, 28.0473, "Africa/Johannesburg", 1753.0),

        // Europe (8 cities)
        WorldCity("gb_london", "London", "United Kingdom", 51.5072, -0.1276, "Europe/London", 11.0),
        WorldCity("fr_paris", "Paris", "France", 48.8566, 2.3522, "Europe/Paris", 35.0),
        WorldCity("de_berlin", "Berlin", "Germany", 52.5200, 13.4050, "Europe/Berlin", 34.0),
        WorldCity("es_madrid", "Madrid", "Spain", 40.4168, -3.7038, "Europe/Madrid", 657.0),
        WorldCity("it_rome", "Rome", "Italy", 41.9028, 12.4964, "Europe/Rome", 21.0),
        WorldCity("ru_moscow", "Moscow", "Russia", 55.7558, 37.6173, "Europe/Moscow", 156.0),
        WorldCity("se_stockholm", "Stockholm", "Sweden", 59.3293, 18.0686, "Europe/Stockholm", 28.0),
        WorldCity("no_oslo", "Oslo", "Norway", 59.9139, 10.7522, "Europe/Oslo", 23.0),

        // Americas & Oceania & East Asia (10 cities)
        WorldCity("us_newyork", "New York", "USA", 40.7128, -74.0060, "America/New_York", 10.0),
        WorldCity("us_chicago", "Chicago", "USA", 41.8781, -87.6298, "America/Chicago", 181.0),
        WorldCity("us_losangeles", "Los Angeles", "USA", 34.0522, -118.2437, "America/Los_Angeles", 89.0),
        WorldCity("us_houston", "Houston", "USA", 29.7604, -95.3698, "America/Chicago", 15.0),
        WorldCity("ca_toronto", "Toronto", "Canada", 43.6532, -79.3832, "America/Toronto", 76.0),
        WorldCity("br_saopaulo", "Sao Paulo", "Brazil", -23.5505, -46.6333, "America/Sao_Paulo", 760.0),
        WorldCity("jp_tokyo", "Tokyo", "Japan", 35.6762, 139.6503, "Asia/Tokyo", 40.0),
        WorldCity("kr_seoul", "Seoul", "South Korea", 37.5665, 126.9780, "Asia/Seoul", 38.0),
        WorldCity("au_sydney", "Sydney", "Australia", -33.8688, 151.2093, "Australia/Sydney", 19.0),
        WorldCity("au_melbourne", "Melbourne", "Australia", -37.8136, 144.9631, "Australia/Melbourne", 31.0),
    )

    fun findById(id: String?): WorldCity? =
        if (id.isNullOrBlank()) null else cities.firstOrNull { it.id == id }
}
