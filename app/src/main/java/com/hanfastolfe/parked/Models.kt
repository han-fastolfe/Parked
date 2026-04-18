package com.hanfastolfe.parked

data class Site(
    val url: String,
    val username: String,
    val password: String
)

data class OrganizationConfig(
    val site: Site,
    val name: String,
    val bannerUrl: String?,
    val logoUrl: String?,
    val bannerPath: String?,
    val logoPath: String?,
    val color: String?,
    val lots: List<ParkingLot>,
    val lastUpdated: Long? = null,
    val bannerUpdated: Long? = null,
    val logoUpdated: Long? = null,
    val localBannerFile: String? = null,
    val localLogoFile: String? = null
)

data class ParkingLot(
    val name: String,
    val allowedListUrl: String,
    val visitorListUrl: String,
    val watchedListUrl: String?,
    val logoUrl: String?,
    val allowedPath: String,
    val visitorPath: String,
    val watchedPath: String?,
    val logoPath: String?,
    val color: String?,
    val allowedUpdated: Long? = null,
    val visitorUpdated: Long? = null,
    val watchedUpdated: Long? = null,
    val logoUpdated: Long? = null,
    val localAllowedFile: String? = null,
    val localVisitorFile: String? = null,
    val localWatchedFile: String? = null,
    val localLogoFile: String? = null
)

data class AllowedPlate(
    val plate: String,
    val note: String
)

data class VisitorPlate(
    val plate: String,
    val fromTimestamp: Long,
    val toTimestamp: Long,
    val note: String
)

data class MatchedPlate(
    val plate: String,
    val note: String,
    val listType: String, // "Allowed", "Visitor", "Watched"
    val lotName: String,
    val siteName: String
)
