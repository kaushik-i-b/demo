import React from 'react';
import './Nav.css';
import UserPhoto from "../UserPhoto/UserPhoto";

const Nav: React.FC = () => (
    <nav className=" mr-header">
        <div className="mr-header-section">
            <a className="mr-header-appname mr-header-link " href="/"><span className="mr-header-appname-label">MTR Premium - Demo Customer Provisioning</span></a>
        </div>

        <div>
            <UserPhoto></UserPhoto>
        </div>


    </nav>
);

export default Nav;
