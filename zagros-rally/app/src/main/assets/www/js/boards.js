// What is painted on the shop boards and goods of a bazaar. The picture itself (mat/boards.bin) is made from this list by tools/boards.mjs; the scenery worker and the
// props only need to know where in it everything is. The words are plain names of trades: nobody has told us what these shops are really called.
export const BW=4096,BH=2048;
/* trade, words, second line, style (f printed sheet, a metal panel, p painted sheet, l light box), colours (see tools/boards.mjs), pictures at the right and at the left */
export const SG=[
['veg','سەوزە و میوە','تازە و خۆماڵی','f',0,'fruit','veg'],['veg','میوەفرۆشی','هەموو جۆرە میوەیەک','f',1,'orange','fruit'],['veg','سەوزەفرۆشی','سەوزەی تازەی ڕۆژانە','p',0,'veg',''],
['meat','قەسابخانە','گۆشتی تازەی خۆماڵی','f',2,'meat','meat2'],['meat','گۆشتفرۆشی','گۆشتی گوێرەکە و بەرخ','l',2,'meat',''],
['bread','نانەواخانە','نانی گەرم','f',3,'bread','wheat'],['bread','سەمون و نان','تازە و گەرم','p',3,'samun',''],
['kebab','کەبابخانە','کەباب، تکە و جگەر','f',4,'kebab','flame'],['kebab','چێشتخانە','نانی نیوەڕۆ و ئێوارە','a',2,'plate',''],['falafel','فەلافل','لەفە و سەندەویچ','f',5,'wrap','falafel'],
['tea','چایخانە','','p',6,'tea','tea'],['sweet','شیرینی','پاقلاوە، کێک و شیرینی','f',7,'baklava','cake'],['nuts','چەرەسات','گوڵەبەڕۆژە، فستق و بادەم','f',8,'nuts','nuts2'],['nuts','عەتاری','بەهارات و گژوگیا','p',1,'spice',''],
['men','جلوبەرگی پیاوان','قەمیس، پانتۆڵ و چاکەت','a',9,'suit',''],['kids','جلوبەرگی منداڵان','بۆ هەموو تەمەنێک','f',10,'tshirt','balloon'],['women','جلوبەرگی ئافرەتان','','f',11,'dress','bag'],['kurdi','جلی کوردی','بۆ ژنان و پیاوان','a',11,'kdress',''],
['fabric','قوماش','هەموو جۆرە قوماشێک','f',12,'rolls','rolls2'],['shoe','پێڵاو','پێڵاوی پیاوان و منداڵان','f',13,'sneaker','boot'],['shoe','پێڵاو و جانتا','','l',9,'boot','bag'],
['home','کەلوپەلی ناوماڵ','قاپ، مەنجەڵ و پلاستیک','f',14,'pot','bucket'],['home','پێداویستی ناوماڵ','','p',4,'bucket',''],['phone','مۆبایل','کڕین، فرۆشتن و چاککردنەوە','f',15,'phone','headset'],['phone','چاککردنەوەی مۆبایل','سیمکارت و کارتی مۆبایل','l',15,'phone',''],
['pharm','دەرمانخانە','','l',16,'cross','cross'],['pharm','دەرمانخانە','','a',16,'cross',''],['build','کەرەستەی بیناسازی','چیمەنتۆ، شیش و بۆری','f',17,'bricks','drill'],['build','بۆیە و کەرەستە','بۆیەی ماڵ و ئاسن','f',10,'paint','roller'],
['farm','پێداویستی کشتوکاڵی','تۆو، پەین و دەرمان','f',0,'tractor','wheat'],['farm','تۆو و پەین','','p',7,'wheat',''],['tyre','پەنچەرچی','تایە و پەنچەر','p',5,'wheel',''],['tyre','تایە و پاتری','','f',18,'wheel','battery'],
['oil','ڕۆنی ئۆتۆمبێل','گۆڕینی ڕۆن و فلتەر','f',19,'oilcan','filter'],['gas','غازی ماڵان','','p',2,'gas','flame'],['elec','کەلوپەلی کارەبایی','گڵۆپ، وایەر و پانکە','f',20,'bulb','fan'],['elec','کارەباچی','','l',20,'bulb',''],
['barber','سەرتاشخانە','','a',21,'scissor','pole'],['barber','ئارایشتگای پیاوان','','f',21,'scissor','pole'],['tailor','بەرگدوور','دوورینی جلی کوردی','p',8,'sewing',''],['money','گۆڕینەوەی دراو','ناردن و وەرگرتنی پارە','l',0,'cash','coins'],
['gold','زێڕ و زیو','','a',22,'ring','necklace'],['market','مارکێت','خواردەمەنی و پێداویستی ماڵ','f',2,'basket','cans'],['market','خواردەمەنی','','f',14,'cans','basket'],['market','سوپەرمارکێت','','l',2,'basket',''],['market','فرۆشگا','','p',4,'cans',''],
['chick','مریشکی تازە','مریشک و هێلکە','f',5,'hen','eggs'],['juice','شەربەت و ئایسکرێم','','f',23,'juice','cone'],['fish','ماسی تازە','','f',24,'fish','fish'],['rug','فەرش و مافوور','','a',12,'rug','rug'],
['weld','ئاسنگەری','دەرگا، پەنجەرە و لەحیم','p',9,'gate',''],['alum','ئەلەمنیۆم و شووشە','','a',20,'window',''],['wood','دارتاشی','دەرگا و مۆبیلیات','p',3,'saw',''],['bike','ماتۆڕ و پاسکیل','فرۆشتن و چاککردنەوە','f',18,'bike','helmet'],
['pen','قرتاسیە','کتێب، دەفتەر و کۆپی','f',20,'pencils','book'],['toy','یاری منداڵان','','f',23,'teddy','balloon'],['milk','ماست و پەنیر','خۆماڵی و تازە','f',24,'cheese','milk'],['cool','ساردکەرەوە و جلشۆر','','a',20,'washer','fan'],
['parts','پارچەی ئۆتۆمبێل','پارچەی یەدەگ','f',19,'gear','battery'],['estate','نووسینگەی خانووبەرە','کڕین و فرۆشتن','l',17,'house','']];
export const SGW=640,SGH=160;
/* other pictures: [left, top, width, height] */
export const PIC={fridge:[0,1600,224,448],fridge2:[224,1600,224,448],rug0:[448,1600,288,448],rug1:[736,1600,288,448],rug2:[1024,1600,288,448],rug3:[1312,1600,288,448],phones:[1600,1600,448,448],shoes:[2048,1600,448,448],toys:[2496,1600,448,448],tools:[2944,1600,448,448],
 pharm:[3392,1600,448,448],fab0:[3840,1600,128,224],fab1:[3968,1600,128,224],fab2:[3840,1824,128,224],fab3:[3968,1824,128,224],rice:[3840,0,256,320],flour:[3840,320,256,320],fert:[3840,640,256,320],water:[3840,960,256,128],carton:[3840,1088,256,128],freezer:[3840,1216,256,160],
 poster:[3840,1376,128,224],price0:[3968,1376,64,56],price1:[4032,1376,64,56],price2:[3968,1432,64,56],price3:[4032,1432,64,56],price4:[3968,1488,64,56],price5:[4032,1488,64,56],price6:[3968,1544,64,56],price7:[4032,1544,64,56]};
/* corners in the picture as [u0,v0,u1,v1], v upwards */
export const uvOf=(x,y,w,h,e=1.2)=>[(x+e)/BW,1-(y+h-e)/BH,(x+w-e)/BW,1-(y+e)/BH],signUV=i=>uvOf(i%6*SGW,Math.floor(i/6)*SGH,SGW,SGH,1.6),picUV=n=>uvOf(...PIC[n]);
/* the boards that suit a trade */
export const TRADE={};SG.forEach((q,i)=>(TRADE[q[0]]=TRADE[q[0]]||[]).push(i));
