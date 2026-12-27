import requests,sys,time,json,collections
b='(35.05,45.75,35.40,46.25)'
q=f'''[out:json][timeout:90];(nwr[waterway]{b};nwr[natural~"^(water|spring|hot_spring|wetland)$"]{b};nwr[water]{b};nwr[man_made~"^(water_well|water_works|water_tower|reservoir_covered|storage_tank|wastewater_plant|pumping_station|pipeline|borehole|manhole)$"]{b};nwr[landuse~"^(reservoir|basin)$"]{b};nwr[amenity~"^(drinking_water|fountain|watering_place|water_point)$"]{b};nwr[emergency=fire_hydrant]{b};nwr["place"]["name"~"^(کانی|سەراو|سه‌راو|سەرچاو)"]{b};);out geom;'''
for i in range(4):
  for h in('overpass.openstreetmap.fr','overpass-api.de'):
    try:
        r=requests.get(f'https://{h}/api/interpreter',params={'data':q},timeout=100,headers={'User-Agent':'map-tool/1.0'});print(h,r.status_code,len(r.content))
        if r.ok and r.text[0]=='{':
            open('dl/water.json','w').write(r.text);E=r.json()['elements'];print(r.json()['osm3s'].get('timestamp_osm_base'))
            K=('waterway','natural','water','man_made','landuse','amenity','emergency','place')
            print(collections.Counter((e['type'],)+tuple(f'{k}={e["tags"][k]}' for k in K if k in e.get('tags',{})) for e in E).most_common(70))
            for e in E:
                n=e.get('tags',{}).get('name')
                if n:print(e['type'],e['id'],n,'|',[f'{k}={e["tags"][k]}' for k in K if k in e['tags']])
            sys.exit()
    except requests.RequestException as x:print(h,str(x)[:90])
  time.sleep(4*(i+1))
