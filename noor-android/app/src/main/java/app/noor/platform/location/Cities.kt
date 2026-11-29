package app.noor.platform.location

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class City(val name: String, val country: String, val latitude: Double, val longitude: Double, val timezone: String) {
    val label: String get() = "$name, $country"
}

/**
 * Offline city list for manual location (FR-001/FR-009: location denial must not block use).
 * Coordinates are city-centre approximations, adequate for prayer-time calculation;
 * users can refine with per-prayer minute adjustments or manual coordinates.
 */
object Cities {
    val all: List<City> = listOf(
        // Arabian Peninsula
        City("Makkah", "Saudi Arabia", 21.4225, 39.8262, "Asia/Riyadh"),
        City("Madinah", "Saudi Arabia", 24.4672, 39.6111, "Asia/Riyadh"),
        City("Riyadh", "Saudi Arabia", 24.7136, 46.6753, "Asia/Riyadh"),
        City("Jeddah", "Saudi Arabia", 21.4858, 39.1925, "Asia/Riyadh"),
        City("Dammam", "Saudi Arabia", 26.4207, 50.0888, "Asia/Riyadh"),
        City("Dubai", "United Arab Emirates", 25.2048, 55.2708, "Asia/Dubai"),
        City("Abu Dhabi", "United Arab Emirates", 24.4539, 54.3773, "Asia/Dubai"),
        City("Sharjah", "United Arab Emirates", 25.3463, 55.4209, "Asia/Dubai"),
        City("Doha", "Qatar", 25.2854, 51.5310, "Asia/Qatar"),
        City("Kuwait City", "Kuwait", 29.3759, 47.9774, "Asia/Kuwait"),
        City("Manama", "Bahrain", 26.2285, 50.5860, "Asia/Bahrain"),
        City("Muscat", "Oman", 23.5880, 58.3829, "Asia/Muscat"),
        City("Sana'a", "Yemen", 15.3694, 44.1910, "Asia/Aden"),
        // Levant & Iraq & Iran & Türkiye
        City("Jerusalem", "Palestine", 31.7683, 35.2137, "Asia/Jerusalem"),
        City("Gaza", "Palestine", 31.5017, 34.4668, "Asia/Gaza"),
        City("Amman", "Jordan", 31.9454, 35.9284, "Asia/Amman"),
        City("Damascus", "Syria", 33.5138, 36.2765, "Asia/Damascus"),
        City("Beirut", "Lebanon", 33.8938, 35.5018, "Asia/Beirut"),
        City("Baghdad", "Iraq", 33.3152, 44.3661, "Asia/Baghdad"),
        City("Erbil", "Iraq", 36.1911, 44.0092, "Asia/Baghdad"),
        City("Tehran", "Iran", 35.6892, 51.3890, "Asia/Tehran"),
        City("Mashhad", "Iran", 36.2605, 59.6168, "Asia/Tehran"),
        City("Istanbul", "Türkiye", 41.0082, 28.9784, "Europe/Istanbul"),
        City("Ankara", "Türkiye", 39.9334, 32.8597, "Europe/Istanbul"),
        City("Konya", "Türkiye", 37.8746, 32.4932, "Europe/Istanbul"),
        // South Asia
        City("Karachi", "Pakistan", 24.8607, 67.0011, "Asia/Karachi"),
        City("Lahore", "Pakistan", 31.5204, 74.3587, "Asia/Karachi"),
        City("Islamabad", "Pakistan", 33.6844, 73.0479, "Asia/Karachi"),
        City("Rawalpindi", "Pakistan", 33.5651, 73.0169, "Asia/Karachi"),
        City("Faisalabad", "Pakistan", 31.4504, 73.1350, "Asia/Karachi"),
        City("Multan", "Pakistan", 30.1575, 71.5249, "Asia/Karachi"),
        City("Peshawar", "Pakistan", 34.0151, 71.5249, "Asia/Karachi"),
        City("Quetta", "Pakistan", 30.1798, 66.9750, "Asia/Karachi"),
        City("Hyderabad", "Pakistan", 25.3960, 68.3578, "Asia/Karachi"),
        City("Sialkot", "Pakistan", 32.4945, 74.5229, "Asia/Karachi"),
        City("Gujranwala", "Pakistan", 32.1877, 74.1945, "Asia/Karachi"),
        City("Bahawalpur", "Pakistan", 29.3956, 71.6836, "Asia/Karachi"),
        City("Sargodha", "Pakistan", 32.0836, 72.6711, "Asia/Karachi"),
        City("Sukkur", "Pakistan", 27.7052, 68.8574, "Asia/Karachi"),
        City("Abbottabad", "Pakistan", 34.1688, 73.2215, "Asia/Karachi"),
        City("Muzaffarabad", "Pakistan", 34.3700, 73.4711, "Asia/Karachi"),
        City("Gilgit", "Pakistan", 35.9208, 74.3080, "Asia/Karachi"),
        City("Delhi", "India", 28.6139, 77.2090, "Asia/Kolkata"),
        City("Mumbai", "India", 19.0760, 72.8777, "Asia/Kolkata"),
        City("Hyderabad", "India", 17.3850, 78.4867, "Asia/Kolkata"),
        City("Lucknow", "India", 26.8467, 80.9462, "Asia/Kolkata"),
        City("Bareilly", "India", 28.3670, 79.4304, "Asia/Kolkata"),
        City("Kolkata", "India", 22.5726, 88.3639, "Asia/Kolkata"),
        City("Bengaluru", "India", 12.9716, 77.5946, "Asia/Kolkata"),
        City("Chennai", "India", 13.0827, 80.2707, "Asia/Kolkata"),
        City("Srinagar", "India", 34.0837, 74.7973, "Asia/Kolkata"),
        City("Ahmedabad", "India", 23.0225, 72.5714, "Asia/Kolkata"),
        City("Dhaka", "Bangladesh", 23.8103, 90.4125, "Asia/Dhaka"),
        City("Chittagong", "Bangladesh", 22.3569, 91.7832, "Asia/Dhaka"),
        City("Sylhet", "Bangladesh", 24.8949, 91.8687, "Asia/Dhaka"),
        City("Kabul", "Afghanistan", 34.5553, 69.2075, "Asia/Kabul"),
        City("Colombo", "Sri Lanka", 6.9271, 79.8612, "Asia/Colombo"),
        City("Malé", "Maldives", 4.1755, 73.5093, "Indian/Maldives"),
        City("Kathmandu", "Nepal", 27.7172, 85.3240, "Asia/Kathmandu"),
        // Central Asia
        City("Tashkent", "Uzbekistan", 41.2995, 69.2401, "Asia/Tashkent"),
        City("Samarkand", "Uzbekistan", 39.6270, 66.9750, "Asia/Samarkand"),
        City("Bukhara", "Uzbekistan", 39.7681, 64.4556, "Asia/Samarkand"),
        City("Almaty", "Kazakhstan", 43.2220, 76.8512, "Asia/Almaty"),
        City("Baku", "Azerbaijan", 40.4093, 49.8671, "Asia/Baku"),
        City("Bishkek", "Kyrgyzstan", 42.8746, 74.5698, "Asia/Bishkek"),
        City("Dushanbe", "Tajikistan", 38.5598, 68.7870, "Asia/Dushanbe"),
        // Southeast & East Asia
        City("Jakarta", "Indonesia", -6.2088, 106.8456, "Asia/Jakarta"),
        City("Surabaya", "Indonesia", -7.2575, 112.7521, "Asia/Jakarta"),
        City("Bandung", "Indonesia", -6.9175, 107.6191, "Asia/Jakarta"),
        City("Medan", "Indonesia", 3.5952, 98.6722, "Asia/Jakarta"),
        City("Makassar", "Indonesia", -5.1477, 119.4327, "Asia/Makassar"),
        City("Kuala Lumpur", "Malaysia", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        City("Penang", "Malaysia", 5.4141, 100.3288, "Asia/Kuala_Lumpur"),
        City("Singapore", "Singapore", 1.3521, 103.8198, "Asia/Singapore"),
        City("Bandar Seri Begawan", "Brunei", 4.9031, 114.9398, "Asia/Brunei"),
        City("Bangkok", "Thailand", 13.7563, 100.5018, "Asia/Bangkok"),
        City("Manila", "Philippines", 14.5995, 120.9842, "Asia/Manila"),
        City("Marawi", "Philippines", 8.0034, 124.2839, "Asia/Manila"),
        City("Beijing", "China", 39.9042, 116.4074, "Asia/Shanghai"),
        City("Hong Kong", "China", 22.3193, 114.1694, "Asia/Hong_Kong"),
        City("Tokyo", "Japan", 35.6762, 139.6503, "Asia/Tokyo"),
        City("Seoul", "South Korea", 37.5665, 126.9780, "Asia/Seoul"),
        // Africa
        City("Cairo", "Egypt", 30.0444, 31.2357, "Africa/Cairo"),
        City("Alexandria", "Egypt", 31.2001, 29.9187, "Africa/Cairo"),
        City("Khartoum", "Sudan", 15.5007, 32.5599, "Africa/Khartoum"),
        City("Tripoli", "Libya", 32.8872, 13.1913, "Africa/Tripoli"),
        City("Tunis", "Tunisia", 36.8065, 10.1815, "Africa/Tunis"),
        City("Algiers", "Algeria", 36.7538, 3.0588, "Africa/Algiers"),
        City("Casablanca", "Morocco", 33.5731, -7.5898, "Africa/Casablanca"),
        City("Rabat", "Morocco", 34.0209, -6.8416, "Africa/Casablanca"),
        City("Fes", "Morocco", 34.0181, -5.0078, "Africa/Casablanca"),
        City("Nouakchott", "Mauritania", 18.0735, -15.9582, "Africa/Nouakchott"),
        City("Dakar", "Senegal", 14.7167, -17.4677, "Africa/Dakar"),
        City("Bamako", "Mali", 12.6392, -8.0029, "Africa/Bamako"),
        City("Kano", "Nigeria", 12.0022, 8.5920, "Africa/Lagos"),
        City("Lagos", "Nigeria", 6.5244, 3.3792, "Africa/Lagos"),
        City("Abuja", "Nigeria", 9.0765, 7.3986, "Africa/Lagos"),
        City("Accra", "Ghana", 5.6037, -0.1870, "Africa/Accra"),
        City("Mogadishu", "Somalia", 2.0469, 45.3182, "Africa/Mogadishu"),
        City("Addis Ababa", "Ethiopia", 9.0300, 38.7400, "Africa/Addis_Ababa"),
        City("Nairobi", "Kenya", -1.2921, 36.8219, "Africa/Nairobi"),
        City("Mombasa", "Kenya", -4.0435, 39.6682, "Africa/Nairobi"),
        City("Dar es Salaam", "Tanzania", -6.7924, 39.2083, "Africa/Dar_es_Salaam"),
        City("Zanzibar", "Tanzania", -6.1659, 39.2026, "Africa/Dar_es_Salaam"),
        City("Johannesburg", "South Africa", -26.2041, 28.0473, "Africa/Johannesburg"),
        City("Cape Town", "South Africa", -33.9249, 18.4241, "Africa/Johannesburg"),
        City("Durban", "South Africa", -29.8587, 31.0218, "Africa/Johannesburg"),
        // Europe
        City("London", "United Kingdom", 51.5074, -0.1278, "Europe/London"),
        City("Birmingham", "United Kingdom", 52.4862, -1.8904, "Europe/London"),
        City("Manchester", "United Kingdom", 53.4808, -2.2426, "Europe/London"),
        City("Bradford", "United Kingdom", 53.7960, -1.7594, "Europe/London"),
        City("Glasgow", "United Kingdom", 55.8642, -4.2518, "Europe/London"),
        City("Dublin", "Ireland", 53.3498, -6.2603, "Europe/Dublin"),
        City("Paris", "France", 48.8566, 2.3522, "Europe/Paris"),
        City("Marseille", "France", 43.2965, 5.3698, "Europe/Paris"),
        City("Brussels", "Belgium", 50.8503, 4.3517, "Europe/Brussels"),
        City("Amsterdam", "Netherlands", 52.3676, 4.9041, "Europe/Amsterdam"),
        City("Rotterdam", "Netherlands", 51.9244, 4.4777, "Europe/Amsterdam"),
        City("Berlin", "Germany", 52.5200, 13.4050, "Europe/Berlin"),
        City("Frankfurt", "Germany", 50.1109, 8.6821, "Europe/Berlin"),
        City("Cologne", "Germany", 50.9375, 6.9603, "Europe/Berlin"),
        City("Vienna", "Austria", 48.2082, 16.3738, "Europe/Vienna"),
        City("Zurich", "Switzerland", 47.3769, 8.5417, "Europe/Zurich"),
        City("Madrid", "Spain", 40.4168, -3.7038, "Europe/Madrid"),
        City("Barcelona", "Spain", 41.3851, 2.1734, "Europe/Madrid"),
        City("Granada", "Spain", 37.1773, -3.5986, "Europe/Madrid"),
        City("Lisbon", "Portugal", 38.7223, -9.1393, "Europe/Lisbon"),
        City("Rome", "Italy", 41.9028, 12.4964, "Europe/Rome"),
        City("Milan", "Italy", 45.4642, 9.1900, "Europe/Rome"),
        City("Sarajevo", "Bosnia and Herzegovina", 43.8563, 18.4131, "Europe/Sarajevo"),
        City("Tirana", "Albania", 41.3275, 19.8187, "Europe/Tirane"),
        City("Pristina", "Kosovo", 42.6629, 21.1655, "Europe/Belgrade"),
        City("Athens", "Greece", 37.9838, 23.7275, "Europe/Athens"),
        City("Copenhagen", "Denmark", 55.6761, 12.5683, "Europe/Copenhagen"),
        City("Stockholm", "Sweden", 59.3293, 18.0686, "Europe/Stockholm"),
        City("Oslo", "Norway", 59.9139, 10.7522, "Europe/Oslo"),
        City("Helsinki", "Finland", 60.1699, 24.9384, "Europe/Helsinki"),
        City("Moscow", "Russia", 55.7558, 37.6173, "Europe/Moscow"),
        City("Kazan", "Russia", 55.7887, 49.1221, "Europe/Moscow"),
        City("Grozny", "Russia", 43.3178, 45.6949, "Europe/Moscow"),
        // Americas & Oceania
        City("New York", "United States", 40.7128, -74.0060, "America/New_York"),
        City("Washington, D.C.", "United States", 38.9072, -77.0369, "America/New_York"),
        City("Chicago", "United States", 41.8781, -87.6298, "America/Chicago"),
        City("Dearborn", "United States", 42.3223, -83.1763, "America/Detroit"),
        City("Houston", "United States", 29.7604, -95.3698, "America/Chicago"),
        City("Dallas", "United States", 32.7767, -96.7970, "America/Chicago"),
        City("Los Angeles", "United States", 34.0522, -118.2437, "America/Los_Angeles"),
        City("San Francisco", "United States", 37.7749, -122.4194, "America/Los_Angeles"),
        City("Toronto", "Canada", 43.6532, -79.3832, "America/Toronto"),
        City("Mississauga", "Canada", 43.5890, -79.6441, "America/Toronto"),
        City("Montreal", "Canada", 45.5017, -73.5673, "America/Toronto"),
        City("Vancouver", "Canada", 49.2827, -123.1207, "America/Vancouver"),
        City("Calgary", "Canada", 51.0447, -114.0719, "America/Edmonton"),
        City("Mexico City", "Mexico", 19.4326, -99.1332, "America/Mexico_City"),
        City("São Paulo", "Brazil", -23.5505, -46.6333, "America/Sao_Paulo"),
        City("Buenos Aires", "Argentina", -34.6037, -58.3816, "America/Argentina/Buenos_Aires"),
        City("Port of Spain", "Trinidad and Tobago", 10.6596, -61.5089, "America/Port_of_Spain"),
        City("Georgetown", "Guyana", 6.8013, -58.1551, "America/Guyana"),
        City("Sydney", "Australia", -33.8688, 151.2093, "Australia/Sydney"),
        City("Melbourne", "Australia", -37.8136, 144.9631, "Australia/Melbourne"),
        City("Perth", "Australia", -31.9505, 115.8605, "Australia/Perth"),
        City("Auckland", "New Zealand", -36.8485, 174.7633, "Pacific/Auckland"),
    )

    fun search(query: String): List<City> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        return all.filter { it.name.lowercase().contains(q) || it.country.lowercase().contains(q) }
            .sortedBy { if (it.name.lowercase().startsWith(q)) 0 else 1 }
    }

    /** Nearest bundled city within [maxKm], used to label a device fix without network geocoding. */
    fun nearest(lat: Double, lng: Double, maxKm: Double = 60.0): City? =
        all.minByOrNull { distanceKm(lat, lng, it.latitude, it.longitude) }
            ?.takeIf { distanceKm(lat, lng, it.latitude, it.longitude) <= maxKm }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
}
