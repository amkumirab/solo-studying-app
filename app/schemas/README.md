# Room schema history

These JSON files are exported by the Room compiler. Keep previous versions
unchanged so migration tests can recreate released databases.

Run `./gradlew :app:kspDebugKotlin` after a schema change, then review and
commit the newly exported version with the migration. The v13 file was
exported before the timestamp index was added. These files contain schema
metadata only, not saved study sessions or user data.
