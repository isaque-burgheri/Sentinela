// SENTINELA: measured internal envelope required. No final dimensions supplied.
// Render e.g. openscad -D 'inner=[55,32,18]' -D 'part="base"' -o base.stl enclosure.scad
// Example numbers above are invocation syntax only, NOT a tested hardware fit.
inner = [0,0,0];
wall = 2;
floor = 2;
lid_thickness = 2;
clearance = 0.35;
part = "base";
assert(min(inner)>0, "Set measured inner=[length,width,height] in mm; final hardware not defined.");
assert(wall>=1.5 && floor>=1.5);
module base() {
    difference() {
        cube([inner[0]+2*wall,inner[1]+2*wall,inner[2]+floor]);
        translate([wall,wall,floor]) cube([inner[0],inner[1],inner[2]+1]);
    }
}
module lid() {
    cube([inner[0]+2*wall,inner[1]+2*wall,lid_thickness]);
    translate([wall+clearance,wall+clearance,lid_thickness])
    difference() {
        cube([inner[0]-2*clearance,inner[1]-2*clearance,2]);
        translate([wall,wall,-1]) cube([inner[0]-2*clearance-2*wall,inner[1]-2*clearance-2*wall,4]);
    }
}
if(part=="base") base(); else if(part=="lid") lid(); else assert(false,"part must be base or lid");
