#!/bin/bash
# Makes the map of Sirwan again: build.sh <pictures folder> <work folder>
#   pictures: img.npy (the town, 0.4 m per pixel, first pixel at x -1000, z -1300), big.npy (the whole map, first pixel at -4096,-4096), air.npy and road8.npy (around.py air, see)
#   work: gets the downloads of city.py (CITY_TMP), the new map in work/map; look at it, then copy it to app/src/main/assets/www/map/sirwan
set -e;P=$1;K=$2;T=$(cd "$(dirname "$0")"&&pwd);M=$K/map;I=$P/img.npy;mkdir -p $K/city $K/streets $M
ln -sf $P/road8.npy $K/city/road8.npy
# streets of OpenStreetMap moved to their true places, with the lanes and own ways of tracks.json and around.json
CITY_TMP=$K/city CITY_OUT=$K/streets python3 $T/../city.py sirwan build
cp $T/../../app/src/main/assets/www/map/sirwan/* $K/streets/* $M/
python3 $T/around.py put $T/homes.json $M $T/around.json
python3 $T/tones.py $I $M;python3 $T/heights.py $I $M;python3 $T/places.py $M
# houses and yards of the town against the picture
python3 $T/roofmap.py $I $M $P/roof.npy;python3 $T/fit.py $I $M;python3 $T/yards.py $I $M
python3 $T/tones.py $I $M;python3 $T/heights.py $I $M;python3 $T/places.py $M
# a yard for every house, its wall 1 to 1.5 m from the street
python3 $T/plots.py $M
# fields, trees and orchards around it
python3 -c "import json;H=json.load(open('$M/houses.json'));json.dump([[h[0],h[1],h[2],h[5],h[6]] for h in H],open('$K/hs.json','w'))"
python3 $T/around.py fields $P/big.npy $P/air.npy $M $K/hs.json $M
python3 $T/orchards.py grain $P/big.npy $P/air.npy $K/hs.json $M $K/grain.npy;python3 $T/orchards.py rows $P/big.npy $P/air.npy $K/grain.npy $K/rows.npy;python3 $T/orchards.py put $K/grain.npy $K/rows.npy $M
python3 -c "import json;p='$M/map.json';m=json.load(open(p));m['city']['ground']=1;json.dump(m,open(p,'w'),separators=(',',':'),ensure_ascii=False)"
# the Halabja Gate and the crossing in the bazaar: carriageways as the picture shows them (last, each runs once)
python3 $T/gate.py $M;python3 $T/cross.py $M
# corrections by 360-degree pictures, district by district (always from the map above: restore it before a second run)
python3 $T/zip01.py $M
python3 $T/zip02.py $M
python3 $T/zip13.py $M
python3 $T/zip07.py $M
python3 $T/zip03.py $M
python3 $T/lanes3.py $M
python3 $T/yards3.py $M
python3 $T/fix4.py $M
python3 $T/fix5.py $M
python3 $T/fix6.py $M
python3 $T/fix7.py $M
python3 $T/fix8.py $M
python3 $T/fix9.py $M
python3 $T/fix10.py $M
python3 $T/fix11.py $M
python3 $T/fix12.py $M
python3 $T/fix13.py $M
python3 $T/fix14.py $M
python3 $T/fix15.py $M
python3 $T/fix16.py $M
python3 $T/fix17.py $M
python3 $T/fix18.py $M
python3 $T/fix19.py $M
python3 $T/fix20.py $M
python3 $T/fix21.py $M
python3 $T/fix22.py $M
python3 $T/fix23.py $M
python3 $T/fix24.py $M
python3 $T/fix25.py $M
python3 $T/fix26.py $M
python3 $T/fix27.py $M
python3 $T/fix28.py $M
python3 $T/fix29.py $M
python3 $T/fix30.py $M
python3 $T/fix31.py $M
python3 $T/fix32.py $M
python3 $T/fix33.py $M
python3 $T/fix34.py $M
python3 $T/fix35.py $M
python3 $T/fix36.py $M
python3 $T/fix37.py $M
python3 $T/fix38.py $M $I
python3 $T/fix39.py $M
python3 $T/fix40.py $M
python3 $T/fix41.py $M
python3 $T/housenos.py $M
